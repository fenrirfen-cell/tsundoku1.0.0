#!/bin/bash
# Screenshots of the last build. $1 = flow (pop79, new79), $2 = sizes, e.g. '["phone"]'. Then waitshots.sh
R=fenrirfen-cell/Mugiverse
gh workflow run mugi-screens.yml -R $R --ref feature/beta79-test -f run_id=$(cat /tmp/run) -f only=$1 -f sizes="${2:-[\"phone\"]}"; sleep 15
gh run list -R $R --workflow mugi-screens.yml -L1 --json databaseId -q '.[0].databaseId' | tee /tmp/srun
