#!/bin/bash
# Short checks on a program with a real queue (apachecli): offers with several groups,
# random and LLM choosers, LLM warm-up. S = W = 1.4M instructions.
set -uo pipefail
R() { sed 's/\r$//' "/work/scripts/$1" | bash -s -- "${@:2}"; }
bash /work/scripts/build_plugin.sh
TASK=java-ranger-regression/apachecli_eqchk
O=/work/checks/apachecli
rm -rf "$O"; mkdir -p "$O"
ARGS=(+isec.trigger=stall +isec.S=1400000 +isec.W=1400000 +isec.K=5)

echo "== random chooser, 150 s"
R run_one.sh "$TASK" isec.StallSearch 101 150 "$O/random" "${ARGS[@]}" +isec.chooser=random
echo "== LLM chooser, 150 s (after warm-up)"
sed 's/\r$//' /work/scripts/warmup_llm.sh | bash
R run_one.sh "$TASK" isec.StallSearch 101 150 "$O/llm" "${ARGS[@]}" +isec.chooser=llm

for v in random llm; do
  f=$O/$v/decisions.jsonl
  echo "-- $v: decisions $(grep -c '"decision"' "$f"), windows $(grep -c window_end "$f")"
  grep -o '"status":"[a-z_0-9]*"' "$f" | sort | uniq -c
  grep -o '"reason":"[a-z]*"' "$f" | sort | uniq -c
  echo "groups offered per decision: $(grep '"decision"' "$f" | grep -o '"key"' | wc -l) keys over $(grep -c '"decision"' "$f") decisions"
  grep -o '"latency_ms":[0-9]*' "$f" | head -8 | tr '\n' ' '; echo
done
grep -m1 '"decision"' "$O/llm/decisions.jsonl" | cut -c1-2500
