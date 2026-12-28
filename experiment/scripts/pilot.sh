#!/bin/bash
# Stage 2 pilot (v2): version A = StallSearch with trigger off (identical to JPF's
# RandomHeuristic, see check 1), on the fixed candidate list, pilot seeds 101-103
# (never reused in the real runs).
# usage: pilot.sh <seconds per run> <parallel jobs>
set -uo pipefail
SECS=$1; PAR=$2
LIST=/work/pilot/candidates.txt
JOBS=/work/pilot/stalls/jobs.txt
mkdir -p /work/pilot/stalls
: > "$JOBS"
for seed in 101 102 103; do
  while read -r t; do
    [ -n "$t" ] && echo "$t $seed" >> "$JOBS"
  done < "$LIST"
done
echo "pilot: $(wc -l < "$JOBS") runs"

run_one() {
  t=$1; seed=$2; secs=$3
  o=/work/pilot/stalls/runs/${t//\//__}/seed$seed
  timeout --kill-after=30 $(( secs + 300 )) bash /work/scripts/run_one.sh "$t" isec.StallSearch "$seed" "$secs" "$o" \
    +isec.trigger=never +isec.chooser=none > /dev/null 2>&1
  echo "done $t seed$seed: $(tail -1 "$o/coverage.csv" 2>/dev/null)"
}
export -f run_one
xargs -P "$PAR" -L1 bash -c 'run_one "$0" "$1" '"$SECS" < "$JOBS"
