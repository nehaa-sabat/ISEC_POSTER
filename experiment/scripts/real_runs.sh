#!/bin/bash
# Real runs (decisions.md D42, D44) on apachecli, seeds 1-5, 600 s each.
# usage: real_runs.sh llm [C|C2] -> LLM version, one at a time, LLM warm-up before each run
#        real_runs.sh nollm P     -> versions A, D, E, P runs at a time
# C2 = C rerun with the corrected prompt (decisions.md D46-D47); same settings otherwise.
# C3 = C2 plus shuffled group order and line execution counts in the prompt (decisions.md D51).
# C3L = C3 with Llama 3 8B (llama3:latest) instead of Qwen2.5-Coder 7B (decisions.md D54).
set -uo pipefail
SEEDS=${SEEDS:-"1 2 3 4 5"}   # D61: extra seeds via SEEDS env; default unchanged
MODE=$1; PAR=${2:-3}
TASK=java-ranger-regression/apachecli_eqchk
SECS=600
COMMON="+isec.S=1400000 +isec.W=1400000 +isec.T=1400000 +isec.K=5"
OUT=/work/runs/apachecli
mkdir -p "$OUT"

run() {   # version seed
  v=$1; seed=$2; o=$OUT/$v/seed$seed
  case $v in
    A) extra="+isec.trigger=never +isec.chooser=none" ;;
    C|C2) extra="+isec.trigger=stall +isec.chooser=llm" ;;
    C3) extra="+isec.trigger=stall +isec.chooser=llm +isec.shuffle=true +isec.show_hits=true" ;;
    C3L) extra="+isec.trigger=stall +isec.chooser=llm +isec.shuffle=true +isec.show_hits=true +isec.llm.model=llama3:latest" ;;
    D) extra="+isec.trigger=stall +isec.chooser=random" ;;
    E) extra="+isec.trigger=stall +isec.chooser=leastvisited" ;;
  esac
  timeout --kill-after=30 $(( SECS + 300 )) bash /work/scripts/run_one.sh "$TASK" isec.StallSearch "$seed" "$SECS" "$o" \
    $COMMON $extra > /dev/null 2>&1
  echo "$(date -u +%T) done $v seed$seed: $(tail -1 "$o/coverage.csv" 2>/dev/null)"
}
export -f run
export OUT TASK SECS COMMON SEEDS

if [ "$MODE" = llm ]; then
  VERSION=${2:-C}
  for seed in $SEEDS; do
    if [ "$VERSION" = C3L ]; then M=llama3:latest; else M=qwen2.5-coder:7b; fi
    bash /work/scripts/warmup_llm.sh "$M" || { echo "$(date -u +%T) SKIPPED $VERSION seed$seed: warm-up failed or model not on CPU (D63)"; continue; }
    run "$VERSION" "$seed"
  done
else
  for seed in $SEEDS; do for v in A D E; do echo "$v $seed"; done; done \
    | xargs -P "$PAR" -L1 bash -c 'run "$0" "$1"'
fi
