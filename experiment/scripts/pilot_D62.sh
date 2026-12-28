#!/bin/bash
# D62 pilot: version A (trigger off), pilot seeds 101 and 102, 600 s, as D56/D41.
# Candidates (one per family, prop1, as D12) whose 20 s screen did not finish (D11).
# The shared impl/ folder is given as LIBSRC so javac and the sourcepath find it.
set -uo pipefail
OUT=/work/pilot/D62/runs
mkdir -p "$OUT"
one() {
  t=$1; seed=$2
  o=$OUT/${t//\//__}/seed$seed
  LIBSRC=/opt/sv-benchmarks/java/$(dirname "$t")/impl \
    timeout --kill-after=30 900 bash /work/scripts/run_one.sh "$t" isec.StallSearch "$seed" 600 "$o" \
    +isec.trigger=never +isec.chooser=none > /dev/null 2>&1
  echo "$(date -u +%T) $t seed$seed: $(tail -1 $o/coverage.csv 2>/dev/null)"
}
export -f one; export OUT
for t in java-ranger-regression/alarm/prop1 java-ranger-regression/replace5_eqchk/prop1; do
  for s in 101 102; do echo "$t $s"; done
done | xargs -P 4 -L1 bash -c 'one "$0" "$1"'
