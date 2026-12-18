#!/usr/bin/env python3
"""Round-2 experiments against a running bench stack (BENCH_ENABLED=true).

  --late N    late/out-of-order events on the stack seeded with N employees (run after bench_latency.py):
              POST /bench/late-events -> docs/evidence/late-events-<N>.json
  --attribution   replay vs current-assignee dwell attribution -> docs/evidence/attribution.json
"""
import argparse
import json
import os
import time

from bench_common import Api


def run(api, path, name, out):
    api.login()
    t = time.time()
    s, d = api.request("POST", path)
    assert s == 200, (s, d)
    res = d["data"]
    res["wall_seconds"] = round(time.time() - t, 1)
    res["generated_at_utc"] = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())
    os.makedirs(out, exist_ok=True)
    p = os.path.join(out, name)
    with open(p, "w") as f:
        json.dump(res, f, indent=2)
    print("wrote", os.path.normpath(p))
    return res


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://localhost:8080/api")
    ap.add_argument("--late", type=int)
    ap.add_argument("--attribution", action="store_true")
    ap.add_argument("--seed-employees", type=int, help="seed this many bench employees first (same seeding call as bench_latency.py)")
    ap.add_argument("--batches", default="1,10,100,1000")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(__file__), "..", "docs", "evidence"))
    a = ap.parse_args()
    api = Api(a.base)
    if a.seed_employees:
        api.login()
        t = time.time()
        s, d = api.request("POST", "/bench/seed?employees=%d&filesPerEmployee=6&seed=42" % a.seed_employees)
        assert s == 200, (s, d)
        print("seeded %d employees in %.1fs" % (a.seed_employees, time.time() - t), flush=True)
    if a.late:
        run(api, "/bench/late-events?batches=%s&seed=1" % a.batches, "late-events-%d.json" % a.late, a.out)
    if a.attribution:
        run(api, "/bench/attribution?employees=300&files=3000&forwardProbs=0.1,0.3,0.5&seed=1", "attribution.json", a.out)


if __name__ == "__main__":
    main()
