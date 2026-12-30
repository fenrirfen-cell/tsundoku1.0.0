#!/bin/bash
# Pushes the beta 79 copies to the side branches and runs a build that is never published. $1 = commit words
set -e
TR='Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>'; ID=(-c user.name=fenrirfen-cell -c user.email=fenrirfen-cell@users.noreply.github.com)
cd /home/claude/beta79/library; git add -A; git diff --cached --quiet || git "${ID[@]}" commit -q -m "$1

$TR"
git push -q origin HEAD:refs/heads/beta79-test 2>&1 | grep -v remote: || true; L=$(git rev-parse HEAD)
cd /home/claude/mugiverse; P=$(git ls-remote origin refs/heads/feature/beta79-test | cut -f1)
export GIT_INDEX_FILE=/tmp/idx79; git read-tree HEAD; git add -A -- . ':!tsundoku'
git update-index --cacheinfo 100644,$(git hash-object -w /home/claude/beta79/main-changes/FriendsWiring.kt),androidApp/src/main/kotlin/com/nuvio/app/readmode/FriendsWiring.kt
git update-index --cacheinfo 160000,$L,tsundoku; T=$(git write-tree)
C=$(printf '%s\n\n%s\n' "$1" "$TR" | git "${ID[@]}" commit-tree $T -p $P); unset GIT_INDEX_FILE
git push -q origin $C:refs/heads/feature/beta79-test 2>&1 | grep -v remote: || true
gh api -X POST repos/fenrirfen-cell/Mugiverse/actions/workflows/fenrir-build.yml/dispatches -f ref=feature/beta79-test -F 'inputs[force]=true' -F 'inputs[beta]=true' -F 'inputs[publish]=false' -F "inputs[quick]=${QUICK:-false}"
sleep 12; gh api 'repos/fenrirfen-cell/Mugiverse/actions/runs?branch=feature/beta79-test&per_page=1' --jq '.workflow_runs[0].id' | tee /tmp/run
