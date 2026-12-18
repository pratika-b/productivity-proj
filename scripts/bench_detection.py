#!/usr/bin/env python3
"""Runs the injected-drop detection experiment (POST /bench/detection) for several seeds; writes docs/evidence/detection-seed<S>.json."""
import argparse
import json
import os
import time

from bench_common import Api


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://localhost:8080/api")
    ap.add_argument("--seeds", default="1,2,3")
    ap.add_argument("--cohort", type=int, default=500)
    ap.add_argument("--periods", type=int, default=6)
    ap.add_argument("--fraction", type=float, default=0.10)
    ap.add_argument("--magnitudes", default="0.10,0.20,0.30,0.40,0.50")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(__file__), "..", "docs", "evidence"))
    a = ap.parse_args()
    api = Api(a.base)
    os.makedirs(a.out, exist_ok=True)
    for seed in a.seeds.split(","):
        api.login()
        t = time.time()
        s, d = api.request("POST", "/bench/detection?cohortSize=%d&periods=%d&dropFraction=%s&magnitudes=%s&seed=%s"
                           % (a.cohort, a.periods, a.fraction, a.magnitudes, seed))
        assert s == 200, (s, d)
        res = d["data"]
        res["wall_seconds"] = round(time.time() - t, 1)
        res["generated_at_utc"] = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())
        path = os.path.join(a.out, "detection-seed%s.json" % seed)
        with open(path, "w") as f:
            json.dump(res, f, indent=2)
        print("wrote", os.path.normpath(path), "pooled score-drop detector:", res["pooledScoreDrop"])


if __name__ == "__main__":
    main()
