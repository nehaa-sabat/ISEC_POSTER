#!/bin/bash
# Run SPF on one SV-COMP Java task with our plug-in (replaces run_task.sh after the pilot).
# usage: run_one.sh <task> <search class> <seed> <max seconds> <out dir> [extra JPF args...]
# env: PLUGIN_JAR (default /work/build/isec.jar), XMX (default 3g)
#      SV_ROOT (task root, default /opt/sv-benchmarks/java), LIBSRC (extra library source root; decisions.md D56)
set -euo pipefail
TASK=$1; SEARCH=$2; SEED=$3; MAX=$4; OUT=$5; shift 5
SV=${SV_ROOT:-/opt/sv-benchmarks/java}
SVCOMMON=/opt/sv-benchmarks/java/common
LIBSP=()
SRCP="$SV/$TASK"
if [ -n "${LIBSRC:-}" ]; then LIBSP=(-sourcepath "$LIBSRC"); SRCP="$SV/$TASK,$LIBSRC"; fi
JPF=/opt/jpf
PLUGIN=${PLUGIN_JAR:-/work/build/isec.jar}
mkdir -p "$OUT/classes"

# Compile: the task, SV-COMP's ObjectFactory, and our symbolic Verifier (not the original).
javac -g -nowarn -encoding UTF-8 -cp "$JPF/jpf-symbc/build/jpf-symbc-classes.jar" "${LIBSP[@]}" -d "$OUT/classes" \
  /work/src/verifier/org/sosy_lab/sv_benchmarks/Verifier.java \
  "$SVCOMMON/org/sosy_lab/sv_benchmarks/ObjectFactory.java" \
  $(find "$SV/$TASK" -name '*.java') > "$OUT/javac.log" 2>&1

CMD=(java -Xmx"${XMX:-3g}" -jar "$JPF/jpf-core/build/RunJPF.jar"
  +target=Main
  +classpath="$OUT/classes"
  +sourcepath="$SRCP"
  +native_classpath+=,"$PLUGIN"
  +listener=isec.CoverageLog
  +isec.out="$OUT/coverage.csv"
  +isec.decisions="$OUT/decisions.jsonl"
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
