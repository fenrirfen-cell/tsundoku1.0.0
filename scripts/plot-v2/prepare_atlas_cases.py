"""Export the existing Atlas benchmark queries without leaking expected titles to the engine.

Pass a reviewed copy of mugiverse-kb/tools/search_benchmark_data.py.
Expected catalog IDs must be independently curated in a separate truth file before running.
"""
import argparse
import ast
import json
from pathlib import Path


def export(path):
    tree = ast.parse(Path(path).read_text(encoding="utf-8"))
    sets = {}
    for stmt in tree.body:
        if isinstance(stmt, ast.Assign) and len(stmt.targets) == 1 and isinstance(stmt.targets[0], ast.Name):
            name = stmt.targets[0].id
            if name in ("TITLES", "PLOTS"):
                sets[name] = ast.literal_eval(stmt.value)
    if set(sets) != {"TITLES", "PLOTS"}:
        raise ValueError("Expected TITLES and PLOTS lists")
    for name, mode in (("TITLES", "title"), ("PLOTS", "plot")):
        for index, (_, query, _) in enumerate(sets[name], 1):
            yield {"case_id": f"{mode}-{index:03d}", "mode": mode, "query": query}


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("dataset")
    p.add_argument("output")
    args = p.parse_args()
    with open(args.output, "x", encoding="utf-8") as out:
        for case in export(args.dataset):
            out.write(json.dumps(case, ensure_ascii=False) + "\n")
