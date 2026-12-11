"""Export only individually reviewed catalog IDs and corresponding original queries.

This is a partial diagnostic subset, never the full independent benchmark.
"""
import json
import hashlib
import unicodedata
from collections import defaultdict
import argparse
from pathlib import Path
from score_benchmark import load, canonical_id


def work_tokens(row):
    """Names supplement IDs for alternate-provider editions; conservative exact normalized aliases."""
    names = {"".join(c for c in unicodedata.normalize("NFKC", n).casefold() if c.isalnum())
             for n in row.get("expected_names", [])}
    return {"id:" + canonical_id(x) for x in row.get("accepted_ids", [])} | {
        "name:" + n for n in names if len(n) >= 4
    }


def exclude_works(rows, audit, prior):
    blocked = set()
    for row in prior:
        blocked.update(work_tokens({**audit.get(row["case_id"], {}), **row}))
    # Transitive alias/ID matches: exclude alternate rows linked to any already exposed work.
    changed = True
    while changed:
        before = len(blocked)
        for row in audit.values():
            tokens = work_tokens(row)
            if tokens & blocked:
                blocked.update(tokens)
        changed = len(blocked) != before
    return [row for row in rows if not work_tokens(row) & blocked]


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("audit")
    p.add_argument("queries")
    p.add_argument("truth_out")
    p.add_argument("queries_out")
    p.add_argument("--exclude-truth", action="append", default=[], help="Exclude works from prior benchmark truth (repeatable)")
    p.add_argument("--per-bucket", type=int, default=0, help="Deterministic bounded diagnostic sample per mode/format")
    a=p.parse_args()
    audit, queries=load(a.audit), load(a.queries)
    if audit.keys()!=queries.keys():
        raise ValueError("Audit and query IDs differ")
    rows=[r for r in audit.values() if r["status"]=="catalog_page_verified"]
    if a.exclude_truth:
        prior = [r for path in a.exclude_truth for r in load(path).values()]
        rows = exclude_works(rows, audit, prior)
    if a.per_bucket < 0:
        raise ValueError("Invalid per-bucket value")
    if a.per_bucket:
        buckets = defaultdict(list)
        for row in rows:
            buckets[(row["mode"], row["format"])].append(row)
        rows = [r for group in sorted(buckets) for r in sorted(
            buckets[group], key=lambda x: hashlib.sha256(x["case_id"].encode()).hexdigest()
        )[:a.per_bucket]]
    if not rows:
        raise ValueError("No verified rows")
    with Path(a.truth_out).open("x", encoding="utf-8") as truth, Path(a.queries_out).open("x", encoding="utf-8") as out:
        for r in rows:
            truth.write(json.dumps({k:r[k] for k in ("case_id","mode","format","accepted_ids")})+"\n")
            out.write(json.dumps(queries[r["case_id"]])+"\n")
    print(f"PARTIAL diagnostic subset: {len(rows)}/{len(audit)} cases; not full benchmark")


if __name__=="__main__":
    main()
