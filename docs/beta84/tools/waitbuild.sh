#!/bin/bash
R=$(cat /tmp/run); for i in $(seq 1 19); do s=$(gh api repos/fenrirfen-cell/Mugiverse/actions/runs/$R --jq '.status+" "+(.conclusion//"")'); case "$s" in completed*) break;; esac; sleep 29; done; echo "$s"
J=$(gh api repos/fenrirfen-cell/Mugiverse/actions/runs/$R/jobs --jq '.jobs[0].id'); gh api repos/fenrirfen-cell/Mugiverse/actions/runs/$R/jobs --jq '.jobs[0].steps[]|select(.status=="in_progress" or .conclusion=="failure")|.name+" "+.status'
case "$s" in completed*) gh api repos/fenrirfen-cell/Mugiverse/actions/jobs/$J/logs > /tmp/b.log; grep -E ' e: |> .* FAILED|::(notice|error)|##\[(notice|error)|tests completed' -A2 /tmp/b.log | sed 's/^[^ ]* //; s#file:///home/runner/work/Mugiverse/Mugiverse/##' | grep -vE '^\s*$|^--' | awk '!x[$0]++' | cut -c1-300 | head -90;; esac
