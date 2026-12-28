#!/bin/bash
# Load the model before an LLM run so no run pays the first-load delay (decisions.md D38).
# usage: warmup_llm.sh [model]  (default qwen2.5-coder:7b; D54 adds llama3:latest)
# D63: with CPU_ONLY=1 the model is loaded on the CPU (num_gpu 0), as in the 7 Nov runs, and the
# script fails unless Ollama reports size_vram = 0 for it. Without CPU_ONLY it behaves as before.
MODEL=${1:-qwen2.5-coder:7b}
OPTS='"num_predict":1'
[ "${CPU_ONLY:-0}" = 1 ] && OPTS='"num_predict":1,"num_gpu":0'
wget -q -O /dev/null --timeout=300 --header='Content-Type: application/json' \
  --post-data='{"model":"'"$MODEL"'","prompt":"ok","stream":false,"keep_alive":"60m","options":{'"$OPTS"'}}' \
  http://host.docker.internal:11434/api/generate || exit 1
if [ "${CPU_ONLY:-0}" = 1 ]; then
  ps=$(wget -q -O - http://host.docker.internal:11434/api/ps)
  vram=$(echo "$ps" | grep -o '"size_vram":[0-9]*' | head -1 | cut -d: -f2)
  echo "llm placement: size_vram=${vram:-unknown}"
  [ "$vram" = 0 ] || exit 1
fi
echo "llm warm"
