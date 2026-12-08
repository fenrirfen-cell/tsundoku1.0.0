"""Refresh the Knowledge Base copy shipped in the app from an APPROVED mugiverse-kb checkout (its main branch).

    python3 scripts/refresh_kb_bundle.py /path/to/mugiverse-kb

Copies dist/v1/*.json to app/src/main/assets/mugi_kb/v1/ (replacing the old copy) and the licence files to
app/src/main/assets/licenses/ (kb_<name>.txt), so every separately licensed file ships with its licence. Checks that
every file listed in index.json is present and matches its sha256 before copying; refuses otherwise.
"""
import hashlib
import json
import pathlib
import shutil
import sys

kb = pathlib.Path(sys.argv[1])
app = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets"
dist = kb / "dist/v1"
index = json.loads((dist / "index.json").read_text())
for name, meta in index["files"].items():
    data = (dist / name).read_bytes()
    if hashlib.sha256(data).hexdigest() != meta["sha256"]:
        sys.exit(f"{name}: sha256 doesn't match index.json — not copying")
out = app / "mugi_kb/v1"
shutil.rmtree(out, ignore_errors=True)
out.mkdir(parents=True)
for f in [dist / "index.json"] + [dist / n for n in index["files"]]:
    shutil.copy2(f, out / f.name)
lic = app / "licenses"
lic.mkdir(exist_ok=True)
(lic / "dango_community_mapping_MIT.txt").unlink(missing_ok=True)  # replaced by kb_dango-community-mapping-MIT.txt
for f in sorted((kb / "LICENSES").glob("*.txt")):
    shutil.copy2(f, lic / ("kb_" + f.name))
print(f"Knowledge Base v{index['version']}: {len(index['files'])} files copied; licences: {[p.name for p in (kb / 'LICENSES').glob('*.txt')]}")
