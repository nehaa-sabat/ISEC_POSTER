#!/bin/bash
# D62: screen the NESTED SV-COMP Java tasks (one level deeper than screen.sh); otherwise identical to screen.sh. Screen SV-COMP Java tasks with plain SPF (random queue order, pilot seed 101).
# usage: screen.sh <seconds per task> <parallel jobs> <group> [group...]
set -uo pipefail
SECS=$1; PAR=$2; shift 2
SV=/opt/sv-benchmarks/java
OUT=/work/pilot/screen_D62
mkdir -p "$OUT"
: > "$OUT/tasks.txt"
for g in "$@"; do
  for d in "$SV/$g"/*/*/; do
    [ -f "$d/Main.java" ] && echo "$g/$(basename "$(dirname "$d")")/$(basename "$d")" >> "$OUT/tasks.txt"
  done
done
echo "screening $(wc -l < "$OUT/tasks.txt") tasks"

run_one() {
  t=$1; o=/work/pilot/screen_D62/runs/${t//\//__}
  EXTRA_SRC=$(dirname "$t")/impl timeout $(( $2 + 60 )) bash /work/scripts/run_task.sh "$t" gov.nasa.jpf.search.heuristic.RandomHeuristic 101 "$2" "$o" > /dev/null 2>&1
}
export -f run_one
xargs -P "$PAR" -I{} bash -c 'run_one {} '"$SECS" < "$OUT/tasks.txt"

# Summary: task, outcome, instructions, ms, covered, first SPF error
{
  echo -e "task\toutcome\tinstructions\tms\tcovered\terror"
  while read -r t; do
    o=$OUT/runs/${t//\//__}
    end=$(grep '^# END' "$o/coverage.csv" 2>/dev/null | head -1)
    err=$(grep -m1 -E 'RuntimeException|Error:|SEVERE|NoClassDef|UnsatisfiedLink' "$o/jpf.log" 2>/dev/null | cut -c1-120)
    if [ -s "$o/javac.log" ] && ! ls "$o/classes/Main.class" > /dev/null 2>&1; then
      echo -e "$t\tcompile_error\t\t\t\t$(head -1 "$o/javac.log" | cut -c1-120)"
    elif [ -n "$end" ]; then
      IFS=, read -r _ ins ms cov reason <<< "$end"
      echo -e "$t\t$reason\t$ins\t$ms\t$cov\t$err"
    else
      last=$(tail -1 "$o/coverage.csv" 2>/dev/null)
      IFS=, read -r ins ms cov <<< "$last"
      echo -e "$t\tcrash\t$ins\t$ms\t$cov\t$err"
    fi
  done < "$OUT/tasks.txt"
} > "$OUT/summary.tsv"
cut -f2 "$OUT/summary.tsv" | tail -n +2 | sort | uniq -c
