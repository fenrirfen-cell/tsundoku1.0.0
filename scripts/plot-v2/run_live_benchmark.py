"""Opt-in Android instrumentation runner for PUBLIC benchmark queries on a disposable emulator.

The query file has case_id, mode (plot/title), query, optional format_hint (enum).
Keep accepted_ids in a separate truth file. Never use a personal device/profile.
"""
import argparse
import base64
import json
import re
import subprocess
import time
from pathlib import Path

TEST = "eu.kanade.presentation.more.PlotLiveBenchmarkTest#runPublicCase"
MARKER = re.compile(r"INSTRUMENTATION_STATUS: plot_result=([A-Za-z0-9+/=]+)")


def extract(stdout, case_id):
    matches = MARKER.findall(stdout)
    if len(matches) != 1:
        raise ValueError("Missing or duplicate instrumentation result")
    result = json.loads(base64.b64decode(matches[0], validate=True))
    if result["case_id"] != case_id or not isinstance(result["ranked_ids"], list):
        raise ValueError("Unexpected instrumentation result")
    return result


def cases(path):
    seen = set()
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        case = json.loads(line)
        if set(case) - {"case_id", "mode", "query", "format_hint"}:
            raise ValueError("Query file must not contain ground truth or other fields")
        if case["case_id"] in seen or case["mode"] not in ("plot", "title"):
            raise ValueError("Duplicate case or invalid mode")
        if not isinstance(case["query"], str) or not 1 <= len(case["query"]) <= 400:
            raise ValueError("Invalid query length")
        seen.add(case["case_id"])
        yield case


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("queries")
    p.add_argument("output")
    p.add_argument("--serial", required=True)
    p.add_argument("--instrumentation", required=True)
    p.add_argument("--public-only", action="store_true", required=True)
    args = p.parse_args()
    if not args.serial.startswith("emulator-"):
        p.error("Use a disposable emulator, not a personal device")
    rows = list(cases(args.queries))
    with open(args.output, "x", encoding="utf-8") as out:
        for case in rows:
            payload = base64.b64encode(json.dumps(case).encode()).decode()
            start = time.monotonic()
            try:
                proc = subprocess.run(
                    ["adb", "-s", args.serial, "shell", "am", "instrument", "-w",
                     "-e", "class", TEST, "-e", "plot_public_only", "yes",
                     "-e", "plot_case", payload, args.instrumentation],
                    capture_output=True, text=True, timeout=90, check=True,
                )
                result = extract(proc.stdout, case["case_id"])
            except (subprocess.SubprocessError, ValueError, KeyError) as exc:
                result = {"case_id": case["case_id"], "ranked_ids": [],
                          "elapsed_ms": round((time.monotonic()-start)*1000),
                          "error": type(exc).__name__}
            out.write(json.dumps(result) + "\n")
            out.flush()
            print(case["case_id"], "failed" if "error" in result else "recorded", flush=True)
            time.sleep(3)  # do not hammer providers between independent cases


if __name__ == "__main__":
    main()
