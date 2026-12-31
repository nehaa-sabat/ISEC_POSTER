# When Symbolic Execution Stalls, Do LLM Choices Matter? (artifact)

Code and data for the ISEC 2027 Student Poster P07 by Neha Sabat, Shyama Shree Padhi,
Bhaskar Sri Viswaroopanand, Vishal Kumar Swain, Sangharatna Godboley and P. Radha Krishna.
The 2-page paper is in [`camera_ready/`](camera_ready/).

The study adds a search plug-in to Symbolic PathFinder (SPF). When coverage stalls, the
plug-in offers the same groups of waiting states to one of three choosers: a local LLM, a
random chooser, or a least-visited chooser. It then compares the coverage each chooser
reaches. All runs are on the SV-COMP Java task `java-ranger-regression/apachecli_eqchk`.

## What is in this repository

| Path | Contents |
|---|---|
| `camera_ready/` | The camera-ready paper (`.docx` and `.pdf`) |
| `experiment/src/java/isec/` | The plug-in: `StallSearch` (trigger, offer, chooser, focus window), `CoverageLog` (coverage listener), `LlmClient` (Ollama client), `Json` |
| `experiment/src/verifier/` | A symbolic `Verifier` class used in place of SV-COMP's original |
| `experiment/docker/Dockerfile` | Build environment: Java 8, jpf-core, jpf-symbc (SPF), Z3, SV-COMP Java benchmarks |
| `experiment/scripts/` | Build, screening, pilot and run scripts (`real_runs.sh` runs the comparison) |
| `experiment/runs/apachecli/` | Raw data of every run used in the paper and the poster |
| `experiment/analysis/` | Analysis scripts; `analysis/out/` holds their saved output |
| `experiment/pilot/`, `experiment/checks/` | Benchmark screening, pilot runs and sanity checks |
| `experiment/realworld/` | The attempt beyond SV-COMP: Apache Commons Codec, Lang and Math entry points (none qualified) |

Each run folder (`runs/apachecli/<configuration>/seed<N>/`) contains `coverage.csv` (coverage
over time), `decisions.jsonl` (every trigger, offer, LLM prompt and reply, choice and focus
window), `command.txt` (the exact SPF command), `jpf.log`, and the start and end times.

### Configuration names

| Folder | Name in the paper | What it does | Seeds |
|---|---|---|---|
| `A` | A | Never triggers (baseline) | 1–20 |
| `C` | **C1** | LLM at stalls, prompt with the example `{"group": 2}` | 1–5 |
| `C2` | C2 | LLM at stalls, prompt without the example | 1–5 |
| `C3` | C3 | LLM at stalls, shuffled offer and execution counts | 1–20 |
| `C3L` | C3 with Llama 3 8B | As C3, with `llama3:latest` instead of Qwen2.5-Coder 7B | 1–5 |
| `D` | D | Random chooser at stalls | 1–20 |
| `E` | E | Least-visited chooser at stalls | 1–20 |

The paper reports seeds 1–5. Seeds 6–20 (A, C3, D, E) were run afterwards for the poster.

## Reproducing the numbers from the stored runs

This needs only Python 3 (no extra packages). From `experiment/analysis/`:

```bash
# Paper, Table 1 and Section 5: seeds 1-5 of A, C (C1), C2, C3, D, E
python select_seeds.py .. ../../paper_5seeds 5 A C C2 C3 D E
python results.py ../../paper_5seeds apachecli 600            # medians, windows with gain, LLM wait, A12
python pvalues.py ../../paper_5seeds/analysis/out/apachecli_runs.csv   # Mann-Whitney p-values
python choice_positions.py ../../paper_5seeds apachecli 600   # which offered position each chooser picked

# Poster: seeds 1-20 of A, C3, D, E
python select_seeds.py .. ../../poster_20seeds 20 A C3 D E
python results.py ../../poster_20seeds apachecli 600
```

The outputs are written to `<folder>/analysis/out/`. They match the saved files in
`experiment/analysis/out/` (`apachecli_*` for the paper, `apachecli_D61_20seeds_*` for the poster).

## Re-running the experiment

Requirements: Docker, and [Ollama](https://ollama.com) on the host with the models
`qwen2.5-coder:7b` (and `llama3:latest` for C3L). The paper's runs used the CPU only;
no GPU is needed.

```bash
cd experiment
docker build -t spf:java8 docker/
```

Run each of the following inside the container, with `experiment/` mounted at `/work`:

```bash
docker run --rm -it -v "$PWD":/work spf:java8 bash
# on Linux, also add:  --add-host=host.docker.internal:host-gateway
```

```bash
bash /work/scripts/build_plugin.sh                 # builds /work/build/isec.jar
bash /work/scripts/real_runs.sh nollm 3            # A, D, E, seeds 1-5, 3 runs in parallel
CPU_ONLY=1 bash /work/scripts/real_runs.sh llm C   # C1 (folder C); likewise C2, C3, C3L
SEEDS="6 7 8 9 10" bash /work/scripts/real_runs.sh nollm 3   # more seeds
```

Each run has a 600-second budget, so the five LLM runs of one configuration take about
an hour. The container reaches Ollama at `host.docker.internal:11434`. With `CPU_ONLY=1`
the model is loaded on the CPU, and a run is skipped if it is not.

### Notes on re-running

- **Exact numbers depend on the machine.** The budget is 600 seconds of wall-clock time,
  so a faster or slower machine executes more or fewer instructions. The paper's main
  comparison is at equal work (the same instruction count), which reduces this effect.
  The stored runs in `runs/` are the data behind the paper.
- **Versions.** jpf-core is pinned to a fixed commit in the Dockerfile. jpf-symbc and the
  SV-COMP benchmarks are cloned at their latest commit when the image is built, and the
  commits are recorded inside the image (`/opt/jpf/jpf-symbc.commit`,
  `/opt/sv-benchmarks.commit`). The paper used SV-COMP commit `f3feef51`. A later build may
  therefore use newer versions of these two.
- The Dockerfile also installs a Kotlin compiler, which the current plug-in does not use.

## Results in brief

On apachecli with five seeds, no LLM version did significantly better than the random or
least-visited chooser at equal work. The 7B model chose mainly by an option's position in
the offer, and for the best LLM version (C3) waiting for the LLM took more than half of each run. Only one of 12
candidate SV-COMP programs stalled repeatedly, so the results rest on one program.
The details are in the paper.
