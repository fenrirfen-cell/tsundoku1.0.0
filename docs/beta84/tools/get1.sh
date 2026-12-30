#!/bin/bash
# $1 flow: wait, fetch, print results
for i in $(seq 1 18); do s=$(gh run view $(cat /tmp/srun_$1) -R fenrirfen-cell/Mugiverse --json status,conclusion -q '.status+" "+.conclusion'); case "$s" in completed*) break;; esac; sleep 30; done; echo $s
case "$s" in completed*) ;; *) exit;; esac
cd /home/claude/mugiverse; git fetch -q origin mugi-screens-beta79-test-$1; rm -rf /tmp/n_$1; mkdir /tmp/n_$1; git archive FETCH_HEAD | tar -x -C /tmp/n_$1; cd /tmp/n_$1
for r in $(find . -name "feature_results*"); do echo "$r: $(grep -c PASS $r) pass"; grep -v PASS $r; done
for J in $(gh api repos/fenrirfen-cell/Mugiverse/actions/runs/$(cat /tmp/srun_$1)/jobs --jq '.jobs[].id'); do gh api repos/fenrirfen-cell/Mugiverse/actions/jobs/$J/logs | grep -E "tabs|on screen: [A-Z]|books: |FATAL" | tail -5 | cut -c30-480; done
