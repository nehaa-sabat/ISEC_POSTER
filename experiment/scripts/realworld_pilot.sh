#!/bin/bash
# D56 step 2: pilot, version A (trigger off), pilot seeds 101 and 102, 600 s, 3 at a time.
set -uo pipefail
OUT=/work/pilot/realworld/runs
mkdir -p "$OUT"
one() {
  t=$1; seed=$2
  case $t in codec_*) lib=commons-codec-1.15 ;; lang_*) lib=commons-lang3-3.12.0 ;; math_*) lib=commons-math3-3.6.1 ;; esac
  o=$OUT/$t/seed$seed
  SV_ROOT=${TASKROOT:-/work/realworld/tasks} LIBSRC=/work/realworld/lib/$lib-src \
    timeout --kill-after=30 900 bash /work/scripts/run_one.sh "$t" isec.StallSearch "$seed" 600 "$o" \
    +isec.trigger=never +isec.chooser=none > /dev/null 2>&1
  echo "$t seed$seed: $(tail -1 $o/coverage.csv 2>/dev/null)"
}
export -f one; export OUT
for t in $(ls ${TASKROOT:-/work/realworld/tasks}); do for s in 101 102; do echo "$t $s"; done; done | xargs -P 3 -L1 bash -c 'one "$0" "$1"'
