#!/usr/bin/env bash
set -euo pipefail
# Only disposable CI emulator; no credentials or extensions installed.
serial="$(adb devices | awk '$1 ~ /^emulator-/ && $2=="device" {print $1; exit}')"
test -n "$serial"
app_apk="$(find app/build/outputs/apk/debug -name '*universal*debug.apk' -print -quit)"
test -n "$app_apk"
test_apk="$(find app/build/outputs/apk/androidTest -name '*.apk' -print -quit)"
test -n "$test_apk"
adb -s "$serial" install -r "$app_apk"
adb -s "$serial" install -r "$test_apk"
component="$(adb -s "$serial" shell pm list instrumentation | tr -d '\r' | awk '/target=app.tsundoku.dev\)/ {sub(/^instrumentation:/,"",$1); print $1; exit}')"
test -n "$component"
mkdir -p plot-v2-results
base=scripts/plot-v2
python3 "$base/verified_subset.py" "$base/atlas_truth_audit.jsonl" "$base/atlas_queries.jsonl" plot-v2-results/truth.jsonl plot-v2-results/queries.jsonl --per-bucket 1
python3 "$base/run_live_benchmark.py" plot-v2-results/queries.jsonl plot-v2-results/results.jsonl --serial "$serial" --instrumentation "$component" --public-only
python3 "$base/score_benchmark.py" plot-v2-results/truth.jsonl plot-v2-results/results.jsonl > plot-v2-results/report.json
cat plot-v2-results/report.json

# Separate, deterministic 20-case assessment; exclude the development work IDs.
# Never use this report to tune the ten-case diagnostic.
mkdir -p plot-v2-results/heldout
python3 "$base/verified_subset.py" "$base/atlas_truth_audit.jsonl" "$base/atlas_queries.jsonl" plot-v2-results/heldout/truth.jsonl plot-v2-results/heldout/queries.jsonl --per-bucket 2 --exclude-truth plot-v2-results/truth.jsonl --exclude-truth "$base/runs/48794074479/heldout/truth.jsonl"
python3 "$base/run_live_benchmark.py" plot-v2-results/heldout/queries.jsonl plot-v2-results/heldout/results.jsonl --serial "$serial" --instrumentation "$component" --public-only
python3 "$base/score_benchmark.py" plot-v2-results/heldout/truth.jsonl plot-v2-results/heldout/results.jsonl > plot-v2-results/heldout/report.json
cat plot-v2-results/heldout/report.json
