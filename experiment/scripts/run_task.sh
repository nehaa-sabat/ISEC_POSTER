#!/bin/bash
# Run SPF on one SV-COMP Java task.
# EXTRA_SRC (optional, D62): extra source folder under $SV, e.g. java-ranger-regression/WBS/impl, compiled and added to the sourcepath. Unset = unchanged.
# usage: run_task.sh <task, e.g. algorithms/BellmanFord-FunSat01> <search class> <seed> <max seconds> <out dir> [extra JPF args...]
set -euo pipefail
TASK=$1; SEARCH=$2; SEED=$3; MAX=$4; OUT=$5; shift 5
SV=/opt/sv-benchmarks/java
JPF=/opt/jpf
mkdir -p "$OUT/classes"

# Compile: the task, SV-COMP's ObjectFactory, and our symbolic Verifier (not the original).
javac -g -nowarn -encoding UTF-8 -cp "$JPF/jpf-symbc/build/jpf-symbc-classes.jar" -d "$OUT/classes" \
  /work/src/verifier/org/sosy_lab/sv_benchmarks/Verifier.java \
  "$SV/common/org/sosy_lab/sv_benchmarks/ObjectFactory.java" \
  $(find "$SV/$TASK" ${EXTRA_SRC:+"$SV/$EXTRA_SRC"} -name '*.java') > "$OUT/javac.log" 2>&1

CMD=(java -Xmx"${XMX:-3g}" -jar "$JPF/jpf-core/build/RunJPF.jar"
  +target=Main
  +classpath="$OUT/classes"
  +sourcepath="$SV/$TASK${EXTRA_SRC:+,$SV/$EXTRA_SRC}"
  +native_classpath+=,/work/build/isec.jar
  +listener=isec.CoverageLog
  +isec.out="$OUT/coverage.csv"
  +isec.max_seconds="$MAX"
  +symbolic.dp=z3
  +vm.storage.class=nil
  +search.multiple_errors=true
  +search.class="$SEARCH"
  +choice.seed="$SEED"
  "$@")
printf '%q ' "${CMD[@]}" > "$OUT/command.txt"; echo >> "$OUT/command.txt"
date -u +%FT%TZ > "$OUT/start.txt"
set +e
"${CMD[@]}" > "$OUT/jpf.log" 2>&1
echo $? > "$OUT/exit_code.txt"
date -u +%FT%TZ > "$OUT/end.txt"
tail -1 "$OUT/coverage.csv"
