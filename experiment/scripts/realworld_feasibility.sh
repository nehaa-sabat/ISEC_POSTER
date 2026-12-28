#!/bin/bash
# D56 step 1: feasibility, version A, seed 99, 30 s, 3 at a time. Does not look at stalls.
set -uo pipefail
OUT=/work/checks/realworld_feasibility
mkdir -p "$OUT"
one() {
  t=$1
  case $t in codec_*) lib=commons-codec-1.15 ;; lang_*) lib=commons-lang3-3.12.0 ;; esac
  SV_ROOT=/work/realworld/tasks LIBSRC=/work/realworld/lib/$lib-src \
    timeout --kill-after=30 120 bash /work/scripts/run_one.sh "$t" isec.StallSearch 99 30 "$OUT/$t" \
    +isec.trigger=never +isec.chooser=none > /dev/null 2>&1
  echo "$t exit=$(cat $OUT/$t/exit_code.txt 2>/dev/null) javac_lines=$(wc -l < $OUT/$t/javac.log) end=$(tail -1 $OUT/$t/coverage.csv 2>/dev/null)"
}
export -f one; export OUT
ls /work/realworld/tasks | xargs -P 3 -I{} bash -c 'one {}'
