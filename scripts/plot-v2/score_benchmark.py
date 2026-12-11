"""Score externally captured Detective results against frozen, independent catalog IDs.

Usage: python score_benchmark.py truth.jsonl results.jsonl
Truth: {"case_id":"...", "format":"Manhua", "accepted_ids":["mu:123"]}
Result: {"case_id":"...", "ranked_ids":["al:456","mu:123"], "elapsed_ms":1234}
Missing/failed responses count as misses. Do not include private library data.
"""
import argparse
import json
import math
import re
from urllib.parse import urlsplit
from collections import defaultdict
from pathlib import Path


def load(path):
    rows = {}
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        row = json.loads(line)
        key = row["case_id"]
        if not isinstance(key, str) or not key or key in rows:
            raise ValueError(f"Invalid or duplicate case_id: {key}")
        rows[key] = row
    return rows


def canonical_id(value):
    """Normalize only known provider path forms; never merge works by title."""
    provider, sep, raw = value.partition(":")
    if not sep or provider not in ("rr", "nu", "wn"):
        return value
    try:
        u = urlsplit(raw)
    except ValueError:
        return value
    hosts = {"rr": {"royalroad.com", "www.royalroad.com"},
             "nu": {"novelupdates.com", "www.novelupdates.com"},
             "wn": {"webnovel.com", "www.webnovel.com", "en.webnovel.com"}}
    if u.netloc and (u.hostname not in hosts[provider] or u.scheme not in ("http", "https")):
        return value
    path = u.path
    if provider == "rr":
        m = re.fullmatch(r"/fiction/(\d+)(?:/[^/]+)?/?", path)
    elif provider == "nu":
        m = re.fullmatch(r"/series/([a-zA-Z0-9-]+)/?", path)
    else:
        m = re.fullmatch(r"/book/(?:[^/]+_)?(\d+)/?", path)
    if m:
        return provider + ":" + m.group(1).lower()
    return value


def score(truth, results):
    if not truth:
        raise ValueError("Empty ground truth")
    if results.keys() - truth.keys():
        raise ValueError("Unexpected result case IDs")
    buckets = defaultdict(list)
    for key, case in truth.items():
        accepted = case["accepted_ids"]
        unindexed = case.get("catalog_status") == "unindexed"
        if not isinstance(accepted, list) or (not accepted and not unindexed) or (accepted and unindexed) or any(
            not isinstance(x, str) or ":" not in x or x.startswith("n:") for x in accepted
        ):
            raise ValueError(f"Catalog IDs required for {key}")
        result = results.get(key, {})
        ids = result.get("ranked_ids", [])
        if not isinstance(ids, list) or any(not isinstance(x, str) for x in ids):
            raise ValueError(f"Invalid ranked_ids for {key}")
        accepted = {canonical_id(x) for x in accepted}
        ids = list(dict.fromkeys(canonical_id(x) for x in ids))
        pos = next((i + 1 for i, x in enumerate(ids) if x in accepted), 0)
        elapsed = result.get("elapsed_ms")
        if elapsed is not None and (not isinstance(elapsed, (int, float)) or not math.isfinite(elapsed) or elapsed < 0):
            raise ValueError(f"Invalid timing for {key}")
        entry = (pos, not ids, key not in results, elapsed, unindexed)
        buckets["All"].append(entry)
        fmt = case.get("format", "Unknown")
        buckets["Format: " + fmt].append(entry)
        mode = case.get("mode", key.split("-", 1)[0])
        if mode in ("plot", "title"):
            buckets["Mode: " + mode].append(entry)
            buckets["Mode: " + mode + " / Format: " + fmt].append(entry)

    report = {}
    for name, rows in buckets.items():
        n = len(rows)
        times = sorted(r[3] for r in rows if r[3] is not None)
        top1 = sum(r[0] == 1 for r in rows)
        top5 = sum(0 < r[0] <= 5 for r in rows)
        report[name] = dict(
            cases=n, top1=top1, top5=top5, top1_pct=round(100 * top1 / n, 2),
            top5_pct=round(100 * top5 / n, 2), coverage=sum(r[0] > 0 for r in rows),
            abstentions=sum(r[1] for r in rows), missing=sum(r[2] for r in rows),
            unindexed=sum(r[4] for r in rows),
            timing_samples=len(times),
            p50_ms=times[math.ceil(len(times)*.5)-1] if times else None,
            p95_ms=times[math.ceil(len(times)*.95)-1] if times else None,
        )
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("truth")
    parser.add_argument("results")
    args = parser.parse_args()
    print(json.dumps(score(load(args.truth), load(args.results)), indent=2))
