#!/usr/bin/env python3
"""Seeds N employees via POST /bench/seed, then measures API latency. Writes docs/evidence/latency-<N>.json.

Every number in the output comes from requests made by this script against the running stack.
"""
import argparse
import json
import os
import platform
import random
import subprocess
import threading
import time

from bench_common import Api, percentile


def sh(cmd):
    try:
        return subprocess.check_output(cmd, shell=True, text=True, stderr=subprocess.DEVNULL).strip()
    except Exception:
        return None


def measure(api_factory, name, make_request, n, warmup, rnd):
    """Sequential measurement on one keep-alive connection. make_request(rnd) -> (method, path, body)."""
    api = api_factory()
    for _ in range(warmup):
        m, p, b = make_request(rnd)
        api.request(m, p, b)
    lat, errors, last_status = [], 0, None
    for _ in range(n):
        m, p, b = make_request(rnd)
        t = time.perf_counter()
        s, _ = api.request(m, p, b)
        lat.append((time.perf_counter() - t) * 1000.0)
        last_status = s
        if not (200 <= s < 300):
            errors += 1
    return summarize(name, lat, errors, last_status)


def summarize(name, lat, errors, last_status=None):
    s = sorted(lat)
    return {
        "endpoint": name, "requests": len(lat), "errors": errors, "last_status": last_status,
        "min_ms": round(s[0], 2), "mean_ms": round(sum(s) / len(s), 2),
        "p50_ms": round(percentile(s, 50), 2), "p95_ms": round(percentile(s, 95), 2),
        "p99_ms": round(percentile(s, 99), 2), "max_ms": round(s[-1], 2),
    }


def concurrent(api_factory, name, make_request, workers, per_worker, seed):
    results, errs = [], [0]
    lock = threading.Lock()
    start_barrier = threading.Barrier(workers)

    def work(i):
        api = api_factory()
        rnd = random.Random(seed + i)
        for _ in range(10):
            m, p, b = make_request(rnd)
            api.request(m, p, b)
        start_barrier.wait()
        local, e = [], 0
        for _ in range(per_worker):
            m, p, b = make_request(rnd)
            t = time.perf_counter()
            s, _ = api.request(m, p, b)
            local.append((time.perf_counter() - t) * 1000.0)
            if not (200 <= s < 300):
                e += 1
        with lock:
            results.extend(local)
            errs[0] += e

    ths = [threading.Thread(target=work, args=(i,)) for i in range(workers)]
    t0 = time.perf_counter()
    for t in ths:
        t.start()
    for t in ths:
        t.join()
    wall = time.perf_counter() - t0
    out = summarize(name, results, errs[0])
    out.update({"workers": workers, "wall_seconds": round(wall, 2), "throughput_rps": round(len(results) / wall, 1)})
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://localhost:8080/api")
    ap.add_argument("--employees", type=int, required=True)
    ap.add_argument("--requests", type=int, default=300)
    ap.add_argument("--warmup", type=int, default=20)
    ap.add_argument("--workers", type=int, default=8)
    ap.add_argument("--per-worker", type=int, default=100)
    ap.add_argument("--out", default=os.path.join(os.path.dirname(__file__), "..", "docs", "evidence"))
    ap.add_argument("--seed", type=int, default=42)
    a = ap.parse_args()

    def factory():
        x = Api(a.base)
        x.token = admin.token
        return x

    admin = Api(a.base)
    admin.login()

    print("seeding %d employees (this can take minutes)..." % a.employees, flush=True)
    t0 = time.time()
    s, d = admin.request("POST", "/bench/seed?employees=%d&filesPerEmployee=6&seed=%d" % (a.employees, a.seed))
    assert s == 200, "seed failed: %s %s" % (s, d)
    seed = d["data"]
    seed_wall = round(time.time() - t0, 1)
    print("seeded in %ss: %s" % (seed_wall, json.dumps(seed["stageSeconds"])), flush=True)
    admin.login()  # fresh token (30 min expiry)

    first, last = seed["firstUserId"], seed["lastUserId"]
    assert last - first + 1 == a.employees, "user ids not contiguous"
    rnd0 = random.Random(a.seed)

    # un-timed setup: score ids for a pool of random users (for the trace endpoint)
    pool = [rnd0.randint(first, last) for _ in range(200)]
    score_ids = {}
    for u in pool:
        st, body = admin.request("GET", "/productivity/scores?userId=%d" % u)
        if st == 200 and body["data"]:
            score_ids[u] = body["data"][0]["id"]
    pool_scores = list(score_ids.items())

    def row_counts():
        c = {}
        for tbl in ["users", "goals", "key_results", "eoffice_events", "work_items", "productivity_scores", "score_sources", "alerts",
                    "survey_submissions", "survey_answers", "audit_logs"]:
            c[tbl] = sh("docker exec athena-db psql -U athena -d athena_dev -tA -c 'select count(*) from %s'" % tbl)
        return c

    counts_before = row_counts()
    ev_counter = [0]

    def new_events(rnd):
        ev_counter[0] += 1
        k = ev_counter[0]
        u = rnd.randint(first, last)
        out = []
        for i in range(25):
            f = "LAT-%d-%d" % (k, i)
            out.append({"eventId": f + "-r", "type": "FILE_RECEIVED", "fileNumber": f, "employeeCode": "B%d" % (u - first + 1),
                        "occurredAt": "2026-07-05T08:00:00Z", "subject": "latency", "category": "BENCH"})
            out.append({"eventId": f + "-d", "type": "FILE_DISPOSED", "fileNumber": f, "employeeCode": "B%d" % (u - first + 1),
                        "occurredAt": "2026-07-06T08:00:00Z"})
        return out

    dup_batch = new_events(random.Random(1))
    admin.request("POST", "/eoffice/events", {"events": dup_batch})   # prime so later posts are all duplicates

    scenarios = [
        ("GET /goals/{id} (point read)", lambda r: ("GET", "/goals/%d" % seed["sampleGoalId"], None), a.requests),
        ("GET /goals?ownerId=&level=INDIVIDUAL", lambda r: ("GET", "/goals?ownerId=%d&level=INDIVIDUAL" % r.randint(first, last), None), a.requests),
        ("GET /goals/{orgGoal}/tree?depth=2", lambda r: ("GET", "/goals/%d/tree?depth=2" % seed["orgGoalId"], None), 100),
        ("GET /productivity/scores?userId=", lambda r: ("GET", "/productivity/scores?userId=%d" % r.randint(first, last), None), a.requests),
        ("GET /productivity/scores/{id}/trace", lambda r: ("GET", "/productivity/scores/%d/trace" % r.choice(pool_scores)[1], None), a.requests),
        ("GET /productivity/scores/{id}/verify (recompute)", lambda r: ("GET", "/productivity/scores/%d/verify" % r.choice(pool_scores)[1], None), a.requests),
        ("GET /alerts?userId=", lambda r: ("GET", "/alerts?userId=%d" % r.randint(first, last), None), a.requests),
        ("GET /eoffice/work-items?assigneeId=", lambda r: ("GET", "/eoffice/work-items?assigneeId=%d" % r.randint(first, last), None), a.requests),
        ("POST /eoffice/events (50 new events)", lambda r: ("POST", "/eoffice/events", {"events": new_events(r)}), 100),
        ("POST /eoffice/events (50 duplicate events)", lambda r: ("POST", "/eoffice/events", {"events": dup_batch}), 100),
        ("POST /productivity/scores/compute (1 user)", lambda r: ("POST", "/productivity/scores/compute",
            {"from": seed["periodStart"], "to": seed["periodEnd"], "cycle": "2026-06", "userIds": [r.randint(first, last)]}), 100),
        ("GET /surveys/{id}/results?groupBy=DEPARTMENT", lambda r: ("GET", "/surveys/%d/results?groupBy=DEPARTMENT" % seed["surveyId"], None), 50),
        ("GET /surveys/{id}/results?groupBy=TEAM", lambda r: ("GET", "/surveys/%d/results?groupBy=TEAM" % seed["surveyId"], None), 50),
        ("GET /audit/verify (full chain walk)", lambda r: ("GET", "/audit/verify", None), 3),
    ]

    seq_results = []
    for name, mk, n in scenarios:
        print("measuring", name, flush=True)
        seq_results.append(measure(factory, name, mk, n, a.warmup if n >= 100 else 1, random.Random(a.seed)))

    by_name = {n: mk for n, mk, _ in scenarios}
    conc_defs = [(n, by_name[n]) for n in (
        "GET /goals?ownerId=&level=INDIVIDUAL", "GET /productivity/scores?userId=", "GET /productivity/scores/{id}/trace",
        "GET /productivity/scores/{id}/verify (recompute)", "POST /eoffice/events (50 new events)")]
    conc_results = []
    for name, mk in conc_defs:
        print("concurrent", name, flush=True)
        conc_results.append(concurrent(factory, name, mk, a.workers, a.per_worker, a.seed))

    st, vr = admin.request("GET", "/audit/verify")
    counts = row_counts()

    env = {
        "cpu_count": os.cpu_count(), "platform": platform.platform(),
        "mem_total_kb": sh("awk '/MemTotal/{print $2}' /proc/meminfo"),
        "docker": sh("docker --version"), "postgres_image": "postgres:16-alpine",
        "backend_image": "eclipse-temurin:17-jre-alpine", "backend_profile": "dev, show-sql=false (Hikari max pool 5)",
        "git_commit": sh("git rev-parse --short HEAD"),
        "client": "python %s stdlib http.client, keep-alive, same host as server (loopback)" % platform.python_version(),
    }
    report = {
        "employees": a.employees, "generated_at_utc": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "environment": env, "seed": {k: v for k, v in seed.items() if k not in ("firstUserId", "lastUserId")},
        "seed_wall_seconds": seed_wall, "table_row_counts_before_measurement": counts_before, "table_row_counts_after_measurement": counts,
        "audit_verify_after_run": vr["data"] if vr else None,
        "method": {"sequential_requests_per_endpoint": a.requests, "warmup": a.warmup, "concurrent_workers": a.workers,
                   "concurrent_requests_per_worker": a.per_worker, "random_seed": a.seed,
                   "note": "Single client on the same machine as the server; latencies are end-to-end HTTP including JSON."},
        "sequential": seq_results, "concurrent": conc_results,
    }
    os.makedirs(a.out, exist_ok=True)
    path = os.path.join(a.out, "latency-%d.json" % a.employees)
    with open(path, "w") as f:
        json.dump(report, f, indent=2)
    print("wrote", os.path.normpath(path))


if __name__ == "__main__":
    main()
