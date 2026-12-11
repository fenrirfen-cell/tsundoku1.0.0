"""Convert public KB JSON and pre-existing Atlas title benchmark to temporary TSV for the JVM harness."""
import base64, json, runpy, sys
from pathlib import Path

def row(items):
    return "\t".join(base64.b64encode(str(x).encode()).decode() for x in items)
kb, labels, directory = sys.argv[1:]
out = Path(directory)
out.mkdir(parents=True, exist_ok=True)
snapshot = json.load(open(kb, encoding="utf-8"))
works = snapshot["works"].copy()
# Assign deterministic negative surrogate keys only in the offline harness.
works.update({str(-i): w for i, (_, w) in enumerate(sorted(snapshot.get("other", {}).items()), 1)})
(out / "works.tsv").write_text("\n".join(row([i, w.get("k", ""), w.get("y", ""), *w["n"]]) for i,w in works.items() if w.get("n")), encoding="utf-8")
(out / "queries.tsv").write_text("\n".join(row([kind, title, *gold]) for kind,title,gold in runpy.run_path(labels)["TITLES"]), encoding="utf-8")
