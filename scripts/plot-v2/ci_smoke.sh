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

# Opt-in device-local plot index (public AniList pages only), built once before the cases.
# PLOT_INDEX=off keeps the previous network-only behaviour for an A/B comparison.
index="${PLOT_INDEX:-on}"
raw="$(adb -s "$serial" shell am instrument -w -e plot_public_only yes -e plot_index "$index" \
  -e class eu.kanade.presentation.more.PlotLiveBenchmarkTest#buildPlotIndex "$component" | tr -d '\r')"
payload="$(printf '%s\n' "$raw" | sed -n 's/^INSTRUMENTATION_STATUS: plot_index_result=//p' | head -1)"
if [ -n "$payload" ]; then printf '%s' "$payload" | base64 -d > plot-v2-results/index.json; else printf '%s\n' "$raw" | tail -20; fi
cat plot-v2-results/index.json 2>/dev/null || true
python3 "$base/verified_subset.py" "$base/atlas_truth_audit.jsonl" "$base/atlas_queries.jsonl" plot-v2-results/truth.jsonl plot-v2-results/queries.jsonl --per-bucket 1
python3 "$base/run_live_benchmark.py" plot-v2-results/queries.jsonl plot-v2-results/results.jsonl --serial "$serial" --instrumentation "$component" --public-only
python3 "$base/score_benchmark.py" plot-v2-results/truth.jsonl plot-v2-results/results.jsonl > plot-v2-results/report.json
cat plot-v2-results/report.json
cat plot-v2-results/results.jsonl

# Separate, deterministic 20-case assessment; exclude the development work IDs.
# Never use this report to tune the ten-case diagnostic.
mkdir -p plot-v2-results/heldout
python3 "$base/verified_subset.py" "$base/atlas_truth_audit.jsonl" "$base/atlas_queries.jsonl" plot-v2-results/heldout/truth.jsonl plot-v2-results/heldout/queries.jsonl --per-bucket 2 --exclude-truth plot-v2-results/truth.jsonl
python3 "$base/run_live_benchmark.py" plot-v2-results/heldout/queries.jsonl plot-v2-results/heldout/results.jsonl --serial "$serial" --instrumentation "$component" --public-only
python3 "$base/score_benchmark.py" plot-v2-results/heldout/truth.jsonl plot-v2-results/heldout/results.jsonl > plot-v2-results/heldout/report.json
cat plot-v2-results/heldout/report.json
cat plot-v2-results/heldout/results.jsonl

# Fresh 20-case sample: excludes the works of BOTH earlier samples (first seen in this run).
mkdir -p plot-v2-results/fresh
python3 "$base/verified_subset.py" "$base/atlas_truth_audit.jsonl" "$base/atlas_queries.jsonl" plot-v2-results/fresh/truth.jsonl plot-v2-results/fresh/queries.jsonl --per-bucket 2 --exclude-truth plot-v2-results/truth.jsonl --exclude-truth plot-v2-results/heldout/truth.jsonl
python3 "$base/run_live_benchmark.py" plot-v2-results/fresh/queries.jsonl plot-v2-results/fresh/results.jsonl --serial "$serial" --instrumentation "$component" --public-only
python3 "$base/score_benchmark.py" plot-v2-results/fresh/truth.jsonl plot-v2-results/fresh/results.jsonl > plot-v2-results/fresh/report.json
cat plot-v2-results/fresh/report.json
cat plot-v2-results/fresh/results.jsonl
