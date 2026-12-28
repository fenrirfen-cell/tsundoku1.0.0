#!/bin/bash
R=fenrirfen-cell/Mugiverse; S=$(cat /tmp/srun)
for i in $(seq 1 22); do s=$(gh run view $S -R $R --json status,conclusion -q '.status+" "+.conclusion'); [[ $s == completed* ]] && break; sleep 25; done; echo $s
