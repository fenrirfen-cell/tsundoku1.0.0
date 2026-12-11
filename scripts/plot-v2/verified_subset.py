"""Export only individually reviewed catalog IDs and corresponding original queries.

This is a partial diagnostic subset, never the full independent benchmark.
"""
import json
import argparse
from pathlib import Path
from score_benchmark import load


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("audit")
    p.add_argument("queries")
    p.add_argument("truth_out")
    p.add_argument("queries_out")
    a=p.parse_args()
    audit, queries=load(a.audit), load(a.queries)
    if audit.keys()!=queries.keys():
        raise ValueError("Audit and query IDs differ")
    rows=[r for r in audit.values() if r["status"]=="catalog_page_verified"]
    if not rows:
        raise ValueError("No verified rows")
    with Path(a.truth_out).open("x", encoding="utf-8") as truth, Path(a.queries_out).open("x", encoding="utf-8") as out:
        for r in rows:
            truth.write(json.dumps({k:r[k] for k in ("case_id","mode","format","accepted_ids")})+"\n")
            out.write(json.dumps(queries[r["case_id"]])+"\n")
    print(f"PARTIAL diagnostic subset: {len(rows)}/{len(audit)} cases; not full benchmark")


if __name__=="__main__":
    main()
