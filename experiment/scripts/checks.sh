#!/bin/bash
# Stage 3 correctness checks for StallSearch (short runs, test build).
set -uo pipefail
R() { sed 's/\r$//' "/work/scripts/$1" | bash -s -- "${@:2}"; }
export PLUGIN_JAR=/work/build_test/isec.jar XMX=2g
mkdir -p /work/build_test/classes
javac -g -source 8 -target 8 -Xlint:-options -nowarn -encoding UTF-8 \
  -cp /opt/jpf/jpf-core/build/jpf.jar:/opt/jpf/jpf-symbc/build/jpf-symbc.jar \
  -d /work/build_test/classes $(find /work/src/java -name '*.java')
jar cf "$PLUGIN_JAR" -C /work/build_test/classes .

TASK=${TASK:-jayhorn-recursive/SatHanoi01}
O=/work/checks
rm -rf "$O"; mkdir -p "$O"

echo "== check 1: trigger=never must replay RandomHeuristic exactly (seed 101)"
R run_one.sh "$TASK" gov.nasa.jpf.search.heuristic.RandomHeuristic 101 60 "$O/random_heuristic"
R run_one.sh "$TASK" isec.StallSearch 101 60 "$O/never" +isec.trigger=never +isec.chooser=none
n=$(( $(grep -c '^[0-9]' "$O/random_heuristic/coverage.csv") < $(grep -c '^[0-9]' "$O/never/coverage.csv") ? $(grep -c '^[0-9]' "$O/random_heuristic/coverage.csv") : $(grep -c '^[0-9]' "$O/never/coverage.csv") ))
if diff <(grep '^[0-9]' "$O/random_heuristic/coverage.csv" | head -n "$n" | cut -d, -f1,3) \
        <(grep '^[0-9]' "$O/never/coverage.csv" | head -n "$n" | cut -d, -f1,3) > /dev/null; then
  echo "PASS: first $n coverage rows identical (instructions, covered)"
else
  echo "FAIL: traces differ"
fi

echo "== check 2: stall + random chooser, small S"
R run_one.sh "$TASK" isec.StallSearch 101 60 "$O/stall_random" +isec.trigger=stall +isec.chooser=random +isec.S=3000 +isec.W=3000
echo "decisions: $(grep -c '"decision"' "$O/stall_random/decisions.jsonl"), windows ended: $(grep -c window_end "$O/stall_random/decisions.jsonl")"
grep -o '"reason":"[a-z]*"' "$O/stall_random/decisions.jsonl" | sort | uniq -c
grep -m2 '"decision"' "$O/stall_random/decisions.jsonl" | cut -c1-400

echo "== check 3: stall + LLM chooser, small S"
R run_one.sh "$TASK" isec.StallSearch 101 120 "$O/stall_llm" +isec.trigger=stall +isec.chooser=llm +isec.S=3000 +isec.W=3000
grep -o '"status":"[a-z_0-9]*"' "$O/stall_llm/decisions.jsonl" | sort | uniq -c
grep -o '"latency_ms":[0-9]*' "$O/stall_llm/decisions.jsonl" | head -5
grep -m1 '"decision"' "$O/stall_llm/decisions.jsonl" | cut -c1-1500
grep -E 'Exception|SEVERE' "$O"/*/jpf.log | head -5
