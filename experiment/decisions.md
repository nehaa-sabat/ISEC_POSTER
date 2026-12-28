# Experiment Decision Log

This log records every decision about the experiment, in the order it was made, with the reason. Newer entries go at the bottom. A decision is only changed by adding a new entry that says what changed and why.

**Status key:**
- **Fixed:** decided and in use.
- **Provisional:** in use, but may still change before the real runs.
- **Pending:** not decided yet.

**Research question:** when Symbolic PathFinder (SPF) stops covering new code, does an LLM's choice of which waiting paths to run next end the stall faster than a random choice made at the same moments?

---

## 1. Platform

### D1. Use SPF on Java programs instead of KLEE on C programs (7 Nov 2026, Fixed)
- **Decision:** the experiment uses Symbolic PathFinder (SPF), the symbolic execution extension of Java PathFinder (JPF). KLEE and C programs are dropped.
- **Why:** the professor ruled out KLEE; the work must be on Java or Kotlin.
- **Effect:** the research question, design and fairness rules carry over unchanged. The KLEE-based abstract and `experiment_plan.md` are out of date in their tool-specific parts.

### D2. Write our code in plain Java, not Kotlin (7 Nov 2026, Fixed)
- **Decision:** the plug-in is written in Java 8.
- **Why:** SPF and its plug-in interface are Java. Kotlin added a compiler and a runtime library without any benefit to the experiment.
- **Note:** the Kotlin compiler (2.1.0) is still inside the Docker image but unused. It will be removed at the next rebuild, which must also pin the benchmark version.

### D3. Run everything in one Docker image (7 Nov 2026, Fixed)
- **Image:** `spf:java8`, built from `docker/Dockerfile`.
- **Java:** `eclipse-temurin:8-jdk-jammy` (OpenJDK 1.8.0_504). SPF's README says it needs Java 8, and the machine has only Java 21 and 26.
- **jpf-core:** `yannicnoller/jpf-core` at commit `0f2f2901cd0ae9833145c38fee57be03da90a64f`, the commit SPF's README links to.
- **jpf-symbc (SPF):** commit `c98bfae2969e51923006e4c922c0f4e4a1cfbdfb`, the master branch on 7 Nov 2026.
- **Build tool:** Ant, as SPF's instructions require.
- **Solver:** Z3, from SPF's bundled `lib/` folder. The OS package `libgomp1` was added because Z3 failed to load without it.
- **Why Docker:** it gives a clean Linux setup and leaves the Windows Java installs untouched.

### D4. Use SV-COMP Java benchmarks (7 Nov 2026, Fixed)
- **Source:** `gitlab.com/sosy-lab/benchmarking/sv-benchmarks`, `java/` folder only, at commit `f3feef51a07ffe7c6ef58f3da3b7fe041af4fd25`.
- **Why:** they are published, widely used, and include programs SPF has been run on before. Self-written programs would be easy to criticise; LLM-C was criticised for exactly this.

### D5. Make SV-COMP inputs symbolic (7 Nov 2026, Fixed)
- **Decision:** replace SV-COMP's `Verifier` class with our own (`src/verifier/.../Verifier.java`). Its `nondetX()` methods call SPF's `Debug.makeSymbolicX(...)`, and `assume()` calls `Debug.assume(...)`.
- **Why:** the original `Verifier` returns random values, which SPF would treat as concrete inputs.

### D6. Fixed SPF settings for every run (7 Nov 2026, Fixed)
| Setting | Value |
|---|---|
| Solver | `symbolic.dp=z3` |
| State matching | `vm.storage.class=nil` (off, standard for SPF) |
| Errors | `search.multiple_errors=true` (keep exploring after an assertion failure) |
| Memory | `-Xmx3g` per run |
| Target | `Main` |

---

## 2. Measurement

### D7. "New code" means a newly executed bytecode instruction (7 Nov 2026, Fixed)
- **Decision:** coverage counts the first execution of each bytecode instruction in classes of the program under test.
- **Excluded classes:** names starting with `java.`, `javax.`, `sun.`, `jdk.`, `com.sun.`, `gov.nasa.`, `org.sosy_lab.` or `isec.`.
- **Why:** it is simple, exact and cheap to compute inside JPF.
- **For the abstract:** it must say "bytecode instructions", not "basic blocks".

### D8. Measure progress in executed instructions (7 Nov 2026, Fixed)
- **Decision:** count every executed bytecode instruction, including library code. This is SPF's measure of "work done", the equivalent of KLEE's instruction count.
- **Limitation:** time spent inside the solver does not show up as instructions. Stalls caused by the solver are invisible to the trigger, and this goes in Limitations.

### D9. Time budget enforced by our monitor (7 Nov 2026, Fixed)
- **Decision:** `CoverageLog` stops the search once the wall-clock budget (`isec.max_seconds`) is used up, checking every 10,000 instructions.
- **Why:** JPF has no built-in time limit.

---

## 3. Base search order

### D10. All versions share a seeded random queue order (7 Nov 2026, Fixed)
- **Decision:** every version uses the same base order as JPF's `RandomHeuristic`: each waiting state gets a random priority, seeded by `choice.seed`. Version A is our search with the trigger switched off.
- **Why:**
  - Our plug-in needs a queue of waiting states, and SPF's default depth-first search has none.
  - A seed gives genuinely different repeats.
  - With an identical base order, the only difference between versions is our intervention.
- **Note:** plain SPF with depth-first search may be run once per program as an extra reference. It is not part of the comparison.

---

## 4. Choosing programs

### D11. Screen candidate groups with plain SPF (7 Nov 2026, Fixed)
- **What was screened:** 237 tasks from `algorithms`, `java-ranger-regression`, `jayhorn-recursive`, `MinePump` and `jpf-regression`.
- **How:** 20 s each, random order, pilot seed 101, 6 at a time.
- **Why these groups:** they contain loops, recursion and data structures that are likely to stall. Other groups are mostly tiny regression tests or rely on strings and arrays that SPF handles poorly. No LLM was involved in screening.
- **Result** (`pilot/screen/summary.tsv`):
  - **Crashed: 40.** Arrays whose size is a symbolic input crashed 22 (14 `NEWARRAY` + 8 `MULTIANEWARRAY`). Solver errors crashed 8, and 10 gave no message.
  - **Finished: 168.** Explored completely within 20 s, so they cannot stall.
  - **Ran out of time: 29.** These are the candidates.

### D12. One program per family, list fixed before measuring stalls (7 Nov 2026, Fixed)
- **Decision:** many candidates are near-copies, such as the `FunSat`, `FunUnsat`, `MemSat` and `MemUnsat` variants of one algorithm. Only one variant per family is kept: `01`/`FunSat01`, or the single variant.
- **Result:** 12 candidates, fixed in `pilot/candidates.txt`. Their order is roughly by coverage reached in screening.
- **Why:** near-copies would count the same program several times and make the results look broader than they are.

### D13. Rule for picking the final programs (7 Nov 2026, Provisional)
- **Decision:** go down `pilot/candidates.txt` in order, and keep the first **4** programs whose median is at least **3 stalls per 10-minute run** in the pilot.
- **If fewer than 3 qualify:** stop, report this, and do not lower the bar quietly.

---

## 5. Pilot (Stage 2)

### D14. Pilot runs (7 Nov 2026, Fixed)
- **Runs:** plain SPF (random order), 12 candidates × pilot seeds **101, 102, 103** × 600 s.
- **Setup:** 4 runs at a time, container limited to 6 CPUs, 3 GB each. Docker has 15.5 GB and 8 CPUs.
- **Pilot seeds are never reused in the real runs.**
- **Output:** `pilot/stalls/`, analysed by `analysis/stall_analysis.py`.
- **Notes:**
  - The pilot used the first build of `CoverageLog`. Later builds only add line-execution counting, so instruction counts and coverage are unaffected.
  - The search-plug-in correctness checks ran at the same time, limited to 1.5 CPUs. This may slow some pilot runs slightly in wall-clock time. Gaps in instructions are unaffected.

### D15. Stall length S and window settings (7 Nov 2026, Pending)
- **Planned rule:**
  - **S:** the 95th percentile of instruction gaps between coverage gains, pooled over that program's 3 pilot runs.
  - **T** (fixed interval) = S; **W** (focus window) = S; **K** (groups offered) = 5.
- **Concern:** with instruction-level coverage, most gaps are tiny, because each newly covered instruction is its own gain. The 95th percentile could therefore be small. The rule is checked against the pilot's gap distribution, before any LLM run. If it changes, the change and reason are recorded here.

---

## 6. The plug-in (Stage 3)

### D16. Where the plug-in sits (7 Nov 2026, Fixed)
- **Decision:** `isec.StallSearch` extends JPF's `HeuristicSearch`. That class keeps the queue of waiting states, and `getNextQueuedState()` chooses the next one, the same role as KLEE's searcher.
- **Verified:**
  - SPF explores correctly under the queue-based searches. BFS, DFS and random order all gave the same 13 states on SPF's `TestInc` example.
  - An SV-COMP program run under random queue order produced a normal coverage log.

### D17. Trigger (7 Nov 2026, Fixed)
- **Settings:** `isec.trigger` = `never` | `interval` (every T instructions) | `stall` (S instructions since the last coverage gain).
- **Counter:** it resets after every window and after every invalid choice.

### D18. Frontier summary (7 Nov 2026, Fixed)
- **Grouping:** each waiting state is grouped by the source line of the **nearest stack frame belonging to the program under test**, skipping library frames.
- **Offer:** the **K = 5 largest groups**, with ties broken by name, so the offer is deterministic.
- **Why:** without grouping, states paused inside Java library code would all collapse onto one library line, which is the library-frame problem raised in the review.
- **Fairness:** every chooser gets exactly the same offer.

### D19. The chooser picks exactly one group (7 Nov 2026, Fixed)
- **Decision:** all choosers pick **one** group.
- **Why:** it's simple, keeps all choosers symmetric, and gives an easy-to-parse LLM reply.

### D20. Focus window (7 Nov 2026, Fixed)
- **What runs first:** the chosen group's states **and their descendants**, so a chosen path can go deeper.
- **Order inside the window:** the same seeded random priority as the base order. This is identical for every chooser.
- **When the window ends:**
  - on any new coverage ("gain")
  - after W instructions ("budget")
  - when no focused state is left ("exhausted")
- **After the window:** the base order resumes.

### D21. Failed groups are excluded once (7 Nov 2026, Fixed)
- **Decision:** a group whose window gained nothing is left out of the **next** offer only, for every chooser.
- **Why:** at temperature 0 the LLM would otherwise keep picking the same failed group (a point from the review). Applying the rule to every chooser keeps the comparison fair.

### D22. Choosers (7 Nov 2026, Fixed)
| Version | Trigger | Chooser |
|---|---|---|
| A | never | none (base random order) |
| B | interval (T = S) | LLM |
| C | stall | LLM (**proposed**) |
| D | stall | random: one of the offered groups, uniformly, from a separate seeded random generator |
| E | stall | **least-visited line**: the offered group whose line has run least often |

- **Why E changed:** KLEE's `nurs:md2u` doesn't exist in SPF. "Least-visited line" is a cheap built-in-style heuristic, similar in spirit to KLEE's coverage-new and subpath-guided searchers.

### D23. LLM settings (7 Nov 2026, Fixed)
| Setting | Value |
|---|---|
| Model | Local Ollama `qwen2.5-coder:7b` |
| Address | `http://host.docker.internal:11434`; verified reachable from the container |
| Decoding | temperature 0, seed 0, `format: json`, at most 32 output tokens |
| Model loading | `keep_alive` 60 min, so the model stays loaded |
| Timeout | 120 s |

- **Prompt contents:**
  - a one-paragraph task description
  - up to 15 not-yet-executed lines from the offered groups' methods, with source text
  - the K groups, each with its source line and number of waiting paths
  - a request for JSON only: `{"group": n}`
- **Waiting:** SPF waits during the call, and the time counts against the run's budget.
- **Bad replies:** an invalid reply, a timeout or an error is logged; nothing is focused, and the counter resets.

### D24. Decision log (7 Nov 2026, Fixed)
- **What's logged:** every trigger, written as one JSON line to `decisions.jsonl`. Each line holds:
  - the instruction count and time
  - the queue size and coverage
  - the excluded groups
  - the groups offered, with path counts and line executions
  - the choice and status
  - the LLM wait
  - the full prompt and reply
- **Window ends:** each also gets a line, with the reason, instructions used and code gained.

---

## 7. Real runs (Stage 4)

### D25. Repeats and order (Provisional, from the plan)
- **Seeds:** 1–5, the same for every version.
- **Order:** all versions of seed 1 run before seed 2.

### D26. Parallel runs (Provisional)
- **Decision:** LLM versions (B, C) run one at a time, because they share the GPU. Versions A, D and E may run in parallel with CPU limits.
- **Check:** each run records instructions per second, to confirm parallel runs didn't slow each other unevenly.

### D27. Budget (Provisional)
- **Decision:** 600 s wall-clock per run, with LLM waiting included. Results are also compared at equal executed instructions.

---

## 8. Working rules

### D28. Never edit a script while jobs are using it (7 Nov 2026, Fixed)
- **Why:** bash reads a script while running it, so editing it mid-run can corrupt the remaining jobs. New behaviour goes into new files, for example `run_one.sh` instead of `run_task.sh`, and tests use a separate build (`build_test/`).

### D29. Keep every raw output and command (Fixed, from the plan)
- **What's kept:** each run folder holds `command.txt`, `jpf.log`, `coverage.csv`, `decisions.jsonl`, the start and end times, and the exit code.
- **Failed runs:** kept and reported, never re-run silently.

---

## 9. Literature position (for the write-up)

### D30. Closest prior work in Java: LLM-C (7 Nov 2026)
- **What LLM-C is:** an arXiv preprint (2601.12274) built on JPF. Its LLM ranks the queue of unexplored paths, simplifies hard constraints and invents inputs.
- **What it lacks:**
  - a random-choice control
  - any separation of the three LLM roles
  - a clear call schedule (Algorithm 1 and Section 5.4 disagree)
  - call counts, latency, repeats, released code and public benchmarks
- **Our contribution:** a controlled test of whether the LLM's *choice* matters at stalls, against random and heuristic choices offered the same options, on public benchmarks, with cost measured.

---

---

## 10. Fixes after the first checks (7 Nov 2026)

### D31. Check 1 passed: trigger off reproduces plain random order (Fixed)
- **Test:** on `jayhorn-recursive/SatHanoi01` with seed 101, our search with `trigger=never` and JPF's `RandomHeuristic` were compared.
- **Result:** the first 69 coverage rows were identical, with the same instruction counts and coverage.
- **Effect:** version A, and the pilot, can use our search with the trigger off.

### D32. Time budget bug found and fixed (Fixed)
- **Bug:** with `search.multiple_errors=true`, JPF clears its "stop" flag every time it records an assertion error, which undoes `Search.terminate()`.
- **Evidence:**
  - Check 1 runs with a 60 s budget ran for 106–108 s and ended at the same instruction count.
  - MinePump, labelled "ran out of time" in screening, actually finished at 841,045 instructions both times.
- **Fix:** `StallSearch` checks the budget whenever it picks the next state. When the budget is used up it returns "no more states", which JPF cannot undo.
- **Verified:** a 30 s run now ends at 34 s. The extra seconds are the current state finishing its step; the overshoot doesn't grow with the budget.
- **Effect on screening (D11):** the 168 "finished" and 40 "crashed" labels are correct. Some of the 29 "ran out of time" programs had actually finished later. The candidate list can therefore only be too large, never too small: no good program was wrongly dropped, and the pilot shows which ones really stall.

### D33. Stop cleanly when memory runs low (Fixed)
- **Problem:** the queue keeps every waiting state in memory. In the first pilot, BinaryTreeSearch reached 3.3 GB against a 3 GB cap.
- **Decision:** `StallSearch` stops the run when less than 300 MB of heap is free (checked after one garbage collection), and records the reason as `memory`.
- **Why:** this avoids crashes that lose the end-of-run record. "Memory" stops are reported like any other outcome.

### D34. Pilot restarted with the fixed code (Fixed)
- **What happened:** the first pilot was stopped after about 9 minutes and archived in `pilot/stalls_v1_aborted/`. It isn't used.
- **Pilot v2:**
  - `StallSearch` with `trigger=never` (identical to the random order, by D31)
  - the same 12 programs, seeds 101–103, 600 s each, 4 at a time
  - output in `pilot/stalls/`
- **Checks:** the correctness checks (`scripts/checks.sh`) ran again at the same time, limited to 1.5 CPUs.

---

## 11. Write-up

### D35. Abstract rewritten for SPF and Java before results (7 Nov 2026, Fixed)
- **What changed:** `abstract/abstract.tex` now describes the SPF and Java study. The KLEE version is kept as `abstract_klee_backup.tex`, `.bib` and `.pdf`.
- **Ground rule:** the text contains only design, related work and facts already measured (the screening counts and check 1). Everything that needs data is marked in red with `\pending{...}`, so it can't be submitted by accident.
- **No promised outcome:** the paper is written so that a tie or a loss for the LLM is a valid finding. Settings are not changed after seeing results.
- **New references:** SPF (Păsăreanu and Rungta, ASE 2010, DOI 10.1145/1858996.1859035, confirmed in two papers' reference lists) and the SV-COMP benchmark repository at commit f3feef51.
- **Still to update:** the separate `architecture_diagram.svg`, which still shows KLEE.

---

## 12. Results of checks 2 and 3 (7 Nov 2026)

### D36. Choosers and LLM connection work (Fixed)
- **Test task:** `jayhorn-recursive/SatHanoi01`, with S = W = 3000.
- **Random chooser:** made 5 decisions. Windows ended on "budget", and a failed group was correctly excluded from the next offer, which then logged `no_groups`.
- **LLM chooser:**
  - The model replied `{"group": 1}`, which parsed correctly.
  - The full prompt and reply were logged.
  - Waits: 50.3 s on the first call (loading the model), then 1.5 s and 1.7 s.
- **Not yet tested:** a program with several groups. This task never had more than 1 waiting state, so it must be re-checked on a program with a real queue.

### D37. Some runs go past the budget because the solver is slow (Fixed)
- **Observation:** SatHanoi01 explored only 34 states in about 106 s, at about 15,000 instructions per second, and finished with no errors. Single Z3 calls took seconds, so the run passed the 60 s budget between two state choices, where nothing checks the time.
- **Fix 1, for fairness:** analysis measures every run's coverage **at exactly the budget time**, using the time stamp on each coverage gain. Work done after the budget never counts.
- **Fix 2, for safety:** a watchdog thread in `CoverageLog` writes the end record (`forced_after_budget`) and stops the JVM if the run is still going 30 s after the budget (`isec.grace_seconds`).
- **Timing:** this is in the source and compiles. It goes into `build/isec.jar` only after the pilot, because replacing a jar that running JVMs are reading can crash them.
- **Pilot impact:** pilot runs that overshoot are killed by `timeout` at budget + 300 s and may have no end record. The analysis uses only events up to 600 s. For those runs, the last gap before 600 s can't be counted as a stall, which can only **undercount** stalls, the conservative direction.
- **Effect on the paper:** this supports a stated limitation: stalls caused by slow solving don't appear as instructions.

### D38. Warm up the LLM before every LLM run (Fixed)
- **Decision:** before each B or C run, send one short request so the model is loaded. The first-call delay (about 50 s here) is model loading, not path selection, and would otherwise hit only the first run.
- **Where:** in the real-run driver script, not in `run_one.sh`, which the pilot is still using.

---

## 13. Pilot results and the reduced study (7 Nov 2026, Option 2)

### D39. The user chose the faster option (Fixed)
- **Decision:** the user is short on time and chose **Option 2**: only the core comparison (A, C, D) on a few programs and seeds. Version B and RQ2 (fixed interval against stall) become future work.
- **Pilot:** stopped after seed 102 to save time. Seed-103 and unfinished runs were moved to `pilot/stalls/incomplete_after_stop/` and not used.

### D40. Pilot finding: coverage saturates within seconds on 10 of 11 programs (Fixed, a result)
- **Source:** `pilot/stalls/profile.csv` (from `analysis/stall_profile.py`), seeds 101–102, cut at 600 s.
- **Ten programs:** coverage reached its final value within **0.3–3.0 s** and never grew again in the remaining ~597 s. Both seeds ended at **identical** coverage (MinePump 411/411, BinaryTreeSearch 151/151, RedBlackTree 291/291, SortedListInsert 78/78, SatAddition 50/50, SatEvenOdd 54/54, SatMultCommutative 52/52; Hanoi and McCarthy91 had only one complete seed).
- **Interpretation:** the remaining code is most likely unreachable. In "Sat" tasks the assertion-failure code can never run, by definition. No chooser can gain anything there, so these plateaus are saturation, not search failures.
- **apachecli is the only exception:** it gained new code until **85.7 s and 165.3 s**, with 8 and 3 gains after 10 s, 6–7 gaps of at least 100,000 instructions, and different final coverage per seed (1,317 against 1,306). The search order matters there.
- **Ackermann and Fibonacci:** both runs were killed without an end record. Their last gains came at 0.4–0.5 s.

### D41. Changed rule for S: 1% of a pilot run's instructions (Fixed; replaces D15's rule)
- **Why the planned rule failed:** half of all gaps are 1 instruction, because each newly covered instruction counts as its own gain. The 95th percentile was therefore only 6–59 instructions, which would make almost every moment a "stall". The concern recorded in D15 was confirmed.
- **New rule:** **S = 1% of the median number of instructions plain SPF executes in 600 s**, from the pilot. For apachecli, the median of 120,721,911 and 156,215,461 is 138.5 M, so **S = 1.4 M** instructions, about 6 s of SPF work.
- **Also:** W = S = 1.4 M, and K = 5.
- **Fairness:** fixed using only plain-SPF pilot data, before any C, D or E run of the real study. It is scale-free, so it can be reused on other programs.

### D42. Only apachecli qualifies, so the study uses one program with 5 seeds (Fixed)
- **Rule check:** under D13, with S from D41, the other 10 programs have one long gap each (the final plateau), which is below the 3-stall bar. Only apachecli qualifies.
- **Decision:** following D13, we did not lower the bar quietly. We report the saturation finding (D40) as a result and run the comparison on **apachecli only**.
- **Runs:** **5 seeds** (1–5), with versions **A, C, D and E**. E needs no LLM, so it costs almost nothing to add. This gives 20 runs of 600 s each.
- **Reported to the user:** whether to also screen more benchmark groups for other qualifying programs.

### D43. apachecli chooser check (Fixed)
- **Test:** `checks/apachecli/`, seed 101, 150 s each.
- **Random chooser:** 18 decisions, 5 groups offered every time, all windows ended on "budget".
- **LLM chooser:** 10 decisions, all replies valid, waits of 6.8–13.7 s per call. The first was 13.7 s even after warm-up; later calls took about 6.8 s.
- **Effect of waiting:** the LLM run executed 27.8 M instructions against 53.8 M for random in the same time. This is why we also compare at equal instructions.
- **Plug-in build:** `build/isec.jar` was rebuilt with the watchdog (D37) before these checks and is used for all real runs.

### D44. How the real runs are organised (Fixed)
- **C (LLM):** runs one at a time in its own container (2 CPUs), with an LLM warm-up before each run.
- **A, D and E:** run in a second container (5 CPUs), 3 at a time, in seed order. Both containers run at the same time.
- **Check:** every run records instructions per second, and results are also compared at equal instructions.
- **Output:** `runs/apachecli/<version>/seed<N>/`.

---

## 14. First real results (7 Nov 2026)

### D45. apachecli results, 5 seeds × A, C, D, E (Fixed, a result)
- **Source:** `analysis/out/apachecli_summary.md` and `apachecli_runs.csv`, from `analysis/results.py`. All 20 runs ended at the budget (600 s) and none crashed.

| Version | Coverage at 600 s, median (range) | Coverage at equal instructions (84.5 M) | Windows ending in a gain | LLM wait per run | Instructions per second |
|---|---|---|---|---|---|
| A (plain) | 1346 (1300–1403) | 1314 | — | — | 256 k |
| C (LLM at stalls) | 1346 (1300–1375) | 1346 | **0 / 154** | 274 s (median) | 152 k |
| D (random at stalls) | 1403 (1349–1417) | 1339 | 9 / 279 | — | 263 k |
| E (least-visited at stalls) | 1400 (1317–1406) | 1378 | 9 / 297 | — | 266 k |

- **Effect sizes (A12; 0.5 = no difference):**
  - C vs D: 0.16 at the budget, **0.50 at equal instructions**, 0.10 for windows with a gain.
  - C vs E: 0.12, 0.12 and 0.00.
  - D vs A: 0.80 and 0.56. E vs A: 0.70 and 0.60.
- **LLM calls:** all 155 replies were valid. Waits had a median of 7–9 s per call and took about 46% of each run's budget, so C executed about 40% fewer instructions.

### D46. Flaw found: the prompt's example biases the LLM (Fixed, a finding)
- **Observation:** the LLM chose the **2nd** offered group in **117 of 158** decisions (74%). The prompt ends with `Answer with JSON only, for example {"group": 2}`, so the model copies the example.
- **For comparison:** the random chooser picked positions evenly (54–62 each), and least-visited picked mostly positions 4–5.
- **Consequence:** C largely measured "pick position 2", not the LLM's judgement. This is a defect in our prompt, not a tuning setting.
- **What we report:** the first C results, *together with* this flaw. Whether to rerun C with a neutral answer format is decided with the user (D47).

### D47. Rerun C with a neutral answer format (Fixed; user approved)
- **Prompt change:** the only change is the prompt's last line. It was `Answer with JSON only, for example {"group": 2}` and is now `Answer with JSON only, in the form {"group": N}, where N is the number of the chosen group (1 to K).`
- **Unchanged:** everything else, including S, W, K, seeds 1–5, the 600 s budget, the warm-up and the container setup.
- **Output:** the rerun is version **C2** in `runs/apachecli/C2/`. The first C runs are kept and reported as "C, prompt with example".
- **Why this is not tuning:** the example value was a defect that told the model which answer to give. We fix the defect once, before seeing any C2 result, and report both C and C2 whatever C2 shows. No further prompt changes will be made for this submission.
- **One difference in conditions:** C ran at the same time as the A/D/E container, while C2 runs alone. The container settings are the same (2 CPUs). Each run records instructions per second, and the equal-instruction comparison doesn't depend on speed.

### D48. C2 results: the corrected prompt does not change the conclusion (Fixed, a result)
- **Source:** `analysis/out/apachecli_summary.md`. All 5 C2 runs ended at the budget.
- **C2 results:**
  - Coverage at 600 s: median 1317 (1300–1403).
  - Coverage at equal instructions: 1317.
  - Windows ending in a gain: **1 / 163**.
  - LLM wait: 300–323 s per run (about 50–54% of the budget), median 9.0–9.1 s per call.
  - All 165 replies were valid.
- **Effect sizes (A12):**
  - C2 vs D: 0.10 at the budget, 0.42 at equal instructions, 0.16 for windows with a gain.
  - C2 vs E: 0.18, 0.26 and 0.08.
  - C2 vs A: 0.38 and 0.48.
  - C2 vs C: 0.46 and 0.46.
- **Position bias remains:** C2 chose position 1 in 68 decisions, position 2 in 85 and position 3 in 12, and never 4 or 5. That is 93% in the top two. Removing the example only moved choices from position 2 towards position 1, so the model favours the top of the list rather than reasoning about the code.
- **Conclusion for the paper:**
  - On apachecli, intervening at stalls helped even with a random choice (D vs A: 0.80 at the budget).
  - The LLM's choice did not help. At equal instructions it was no better than random (C 0.50, C2 0.42) and worse than least-visited (0.12, 0.26). Within the budget it was worse than both, because waiting took about half of each run.
  - LLM focus windows almost never produced new coverage: 1 of 317 across C and C2, against 18 of 576 for D and E.
- **Reporting:** C2 is the main LLM configuration in the paper. C is reported as "prompt with example", together with the bias it caused.

### D49. Paper scope after the results (Fixed)
- **Not run:** version B (fixed interval). The paper presents fixed-interval calls, as in LLM-C, as future work, and drops the old RQ2.
- **Research questions reported:**
  - RQ1: the LLM against random and least-visited at stalls.
  - RQ2: does intervening at stalls help at all, against A?
- **Main claims:**
  - On 10 of 11 candidate programs, plateaus were saturation, not search failures.
  - On the one program that genuinely stalls, switching paths at stalls helps, the LLM's choice adds nothing, and a free heuristic does best.
- **How the claims are labelled:** preliminary, with one program and 5 seeds.

### D50. Correction to D40: 11 of 12 candidates saturate, not "10 of 11" (Fixed)
- **The error:** D40 and an earlier message to the user said "10 of 11". `profile.csv` lists **10** programs with complete pilot runs: apachecli and 9 that saturate.
- **The other two candidates:** SatAckermann01 and SatFibonacci01 have runs that were stopped without an end record (`pilot/stalls/incomplete_after_stop/`). Their last gains came at 0.38–0.49 s. The seed-101 runs of both reached the 900 s timeout with no further gain, as did Ackermann's seed-102 run.
- **Correct statement:** of 12 candidates, **11 gained no coverage after their first 3 seconds**, and only apachecli kept gaining.
- **Identical coverage across seeds:** this holds for the 7 programs with two complete seeds (MinePump, BinaryTreeSearch, RedBlackTree, SortedListInsert, SatAddition, SatEvenOdd, SatMultCommutative).
- **Abstract:** updated to match.

### D51. Diagnosis of why the LLM lost, and one last LLM version, C3 (Fixed before any C3 result; user approved)
- **Diagnosis** (from the decision logs of C, C2, D and E; groups are offered largest first):
  - D (random): positions 1–3 had 161 windows and 2 gains; positions 4–5 had 118 windows and 7 gains.
  - E (least-visited): positions 1–3 had 47 windows and 0 gains; positions 4–5 had 250 windows and 9 gains.
  - C2 (LLM): positions 1–3 had 163 windows and 1 gain; it never chose position 4 or 5. C: 154 windows, 0 gains, never position 4 or 5.
  - So 16 of the 18 gaining windows of D and E came from the two smallest offered groups, which the LLM never chose. C2 chose the least-visited group in only 10 of 165 decisions.
  - The prompt shows each group's line and size, but not how often the line has already run, which is the information least-visited uses.
- **C3 = C2 plus two changes:**
  1. **Shuffled order.** The same K offered groups are listed in a shuffled order (seeded per run, from a separate random stream, so D's choices are unchanged). The model's preference for the top of the list then no longer always points at the largest groups.
  2. **Execution counts.** Each group's line in the prompt shows "line executed N times so far", where N is the number least-visited uses (bytecode instructions executed on that line).
  - The task text is unchanged and does not tell the model how to use N.
- **Unchanged:** model, temperature, seed, S, W, K, seeds 1–5, the 600 s budget, the warm-up, and 2 CPUs with nothing else running (as C2).
- **Code:** `isec.shuffle` and `isec.show_hits` in `StallSearch` (both off by default, so C and C2 behave as before). `real_runs.sh llm C3`. The jar used for C2 is kept as `build/isec_c2.jar`.
- **What each outcome would mean (fixed in advance):**
  - C3 beats E: the LLM adds something beyond the heuristic's information.
  - C3 ties with E: the LLM helps only when given the heuristic's number; reading the code adds nothing.
  - C3 loses to E or D: the current conclusion stands.
- **Why this is not tuning until the LLM wins:** both changes come from a diagnosis made before C3 ran, and C3 is run once. It is the **last** LLM version for this submission: there will be no C4. C, C2 and C3 are all reported, whatever C3 shows.
- **Reporting the windows by position:** with shuffling, the logged offer order is the shuffled one. The analysis ranks groups by size to compare positions across versions.

### D52. C3 results: as good as random at equal work, not better than least-visited, slower than both (Fixed, a result)
- **Source:** `analysis/out/apachecli_summary.md` and `apachecli_positions.md`. All 5 C3 runs ended at the budget, and all 152 replies were valid.
- **C3 results:**
  - Coverage at 600 s: median **1378** (1303–1403).
  - Coverage at equal instructions: median **1378**, the same as E.
  - Windows ending in a gain: **7 / 147** (4.8%). For comparison, D had 9 / 279 (3.2%) and E had 9 / 297 (3.0%).
  - LLM wait: 332–355 s per run (55–59% of the budget). The median call took 11.5 s (C2: 9.0 s).
- **Effect sizes (A12, at the budget / at equal instructions / share of windows with a gain):**
  - C3 vs D: 0.26 / 0.60 / 0.64.
  - C3 vs E: 0.22 / 0.38 / 0.88.
  - C3 vs A: 0.50 / 0.58.
  - C3 vs C2: 0.66 / 0.66 / 1.00.
- **Choices:**
  - By size rank, C3 chose ranks 1–3 in 79 windows (1 gain) and ranks 4–5 in 68 windows (6 gains).
  - By the position shown in the prompt, it still chose position **1 in 101 of 152** decisions (66%), position 2 in 31 and position 3 in 20, and never 4 or 5.
  - It chose the least-visited group in 57 of 152 decisions (38%). Always taking the first group shown would have given 42 (28%).
- **Reading (against the outcomes fixed in D51):**
  - C3 does **not** beat E, so the current conclusion stands.
  - The improvement over C2 comes mainly from the shuffle. The model still picks by position, and on a shuffled list that amounts to a nearly random choice.
  - The counts helped a little (38% vs 28% least-visited picks).
  - Within the budget, waiting outweighs any gain from better choices.
- **Side effect on earlier numbers:** the equal-instruction point is the lowest count any run reached at 600 s. It moved from 84,500,598 to **83,155,475** (C3 seed 1). The values that changed:
  - C's median at equal instructions went from 1346 to **1303**.
  - C vs D went from 0.50 to **0.34**, C vs E from 0.12 to **0.08**, and C2 vs C from 0.46 to **0.60**.
  - The C2, D, E and A values at equal instructions did not change.
- **Naming in the paper:** C1 = prompt with the example (old "C"), C2 = without the example, and C3 = shuffled list with execution counts.
- **No further LLM versions** for this submission (D51).
- **Abstract:**
  - Table 2 now lists C1–C3, with equal work at 83.2M instructions.
  - The RQ1 text and the summary paragraph describe C3.
  - Limitations say C3 is exploratory.
  - To stay at 2 pages, two details left the screening paragraph (the crash cause and the identical coverage across seeds; both remain in D40 and D50), and the figure's rows were moved closer together.

### D53. The professor's revision of the abstract, checked against our data (8 Nov 2026, a check)
- **Source:** the professor's edited `abstract.pdf` in the top-level folder (8 Nov, 3:59 pm). Its `.tex` source is not in our folder, so `abstract/abstract.tex` is still our older version.
- **Main changes by the professor:**
  - Authors are anonymous, and the paper uses the full ACM format with CCS concepts.
  - The paper now has Introduction, Related Work, Approach, Setup, Results, Threats and Conclusion sections.
  - The configuration table moved into the text.
  - Mann–Whitney p-values with Holm correction were added.
  - RQ2 is softened to "may help", and its equal-work values were added.
- **Verified:**
  - Every coverage number, window count, wait and A12 matches `analysis/out/apachecli_summary.md`. This includes the new D vs A 0.56 and E vs A 0.60 at equal work.
  - The screening counts 237 / 168 / 40 / 29 and the 12 candidates match D11 and D12.
- **p-values:** our scripts had not computed any. They were recomputed with `analysis/pvalues.py` (output in `analysis/out/apachecli_pvalues.txt`), which runs a two-sided Mann–Whitney test, exact and normal approximation.
  - The professor's p = 0.14 (D vs A at 600 s) and p = 0.67 (C3 vs D at equal work) match the normal approximation (0.139 and 0.671).
  - "No difference was significant after correction" holds. The smallest uncorrected values are C1 vs E at equal work (0.024 exact, 0.036 approx) and C2 vs D at 600 s (0.040, 0.047). Both are above 0.05 after Holm correction with three or more tests. In both, the LLM was the one behind.
- **Error found:** the PDF says "In a 600 s pilot (three seeds)". The pilot was stopped after seed 102 (D39), so it used **two** seeds (101 and 102), and two programs had only one complete seed (D40, D50). The text should say "two seeds".
- **Raised with the user:**
  - The header dates "February 18–20, 2027" could not be confirmed, because the ISEC 2027 site showed no dates. Mumbai and "20th" are correct.
  - Table 1 is not referred to in the text.
  - The paper does not say how many tests the Holm correction covers.
  - For C3 the seed also sets the shuffle, so "the seeds vary only the base order" is not exact.
  - The ConcoLLMic sentence makes the $0.21 cost sound like the scheduler's cost and drops "on four programs".
  - The introduction says the existing tools compare with random, but LLM-C has no random control.

### D54. Second model family for the camera-ready: C3-L = C3 with Llama 3 8B (25 Dec 2026, fixed before any C3-L result; user approved)
- **Why:** reviewer 1 asked whether a larger model or a second model family behaves the same. A larger model is not practical on this PC (no NVIDIA GPU; Qwen 7B calls already took 11.5 s).
- **C3-L = C3 with one change:** `+isec.llm.model=llama3:latest` (Meta Llama 3, 8.0B, Q4_0, already installed in Ollama). Everything else is as in C3: same jar (`build/isec.jar`, built 7 Nov before the C3 runs), same prompt (shuffled offer, execution counts), apachecli, seeds 1–5, 600 s, S = W = T = 1.4M, K = 5, temperature 0. The prompt is **not** adapted to Llama.
- **Run:** `real_runs.sh llm C3L`, one run at a time, with the warm-up now loading the model being tested (`warmup_llm.sh <model>`, Qwen by default).
- **Reported whatever it shows.** Analysis:
  - position of the chosen group in the offer (as in D52);
  - coverage at 600 s, and invalid replies;
  - coverage at equal work. If every C3-L run reaches 83,155,475 instructions, compare there. If one does not, Table 1 is **not** recomputed; C3-L is reported separately at its own lowest count, and this is said.
- **Scope:** one extra model on one program, so it can only say whether position bias also appears in a second family, not that it holds in general.

### D55. C3-L results: Llama 3 8B shows position bias too, and waits even longer (25 Dec 2026, a result)
- **Runs:** all 5 seeds ended at the budget, exit code 0 (`runs/C3L_console.log`). A 60 s smoke test (seed 99) is in `checks/smoke_C3L` and is not part of the results.
- **Source:** `analysis/out/apachecli_with_C3L_summary.md`, `_positions.md` and `_runs.csv`, made on a **copy** of the runs, so `apachecli_summary.md` and Table 1 are unchanged. The recomputed C1/C2/C3 position shares (74%, 41%+52%, 66%) match the paper.
- **Replies:** 85 decisions, all valid. The median call took 25.4 s (Qwen C3: 11.5 s). Outside a run a call took 4.5 s, so the slowdown is probably SPF and the model sharing the machine. That is not measured.
- **Position in the shown (shuffled) list:**
  - position 1: 49 times (58%)
  - position 2: 1 (1%)
  - position 3: 5 (6%)
  - position 4: 21 (25%)
  - position 5: 9 (11%)
  - Qwen C3 chose position 1 66% of the time. With a shuffled list, a content-blind chooser would pick position 1 about 20% of the time.
- **Waiting:** median 463.5 s of 600 s (77%). Qwen C3: 341 s (57%).
- **Instructions:** C3-L runs reached only 45.0M–50.7M instructions, below the paper's equal-work point (83.2M). So C3-L cannot be compared at 83.2M.
- **Coverage at 600 s:**
  - C3-L per seed: 1389, 1346, 1300, 1389, 1303 (median 1346).
  - vs D: Â12 = 0.16, p = 0.087 (exact).
  - vs E: 0.16, p = 0.079.
  - vs C3: 0.42, p = 0.72.
  - vs A: 0.40, p = 0.61.
  - None is significant even before correction.
- **Secondary, at C3-L's own lowest count (44,963,919 instructions, all versions cut there):**
  - C3-L median 1346; C3 1375; D 1303; E 1317; A 1303.
  - C3-L vs D 0.64, vs E 0.58, vs C3 0.50.
  - This point is early in the run, before most stalls are resolved. It is **not** the paper's equal-work measure, so it is not used in the paper.
- **Conclusion:** the second family also chose mainly by position in the shuffled list. The position-bias finding is not specific to Qwen. Nothing else in the paper changes.

### D56. Programs beyond SV-COMP: real Apache Commons library code (25 Dec 2026, fixed before any run; user asked for it)
- **Why:** reviewer 2 asked to go beyond SV-COMP, to larger real-world Java libraries.
- **Considered and not used:** ARG-V (arXiv:2602.04786). Its 68 generated benchmarks average 41.7 lines per file, about SV-COMP size, so they are not "larger libraries". Some were merged into SV-COMP itself.
- **Libraries:** complete, unmodified source of **Apache Commons Codec 1.15** and **Apache Commons Lang 3.12.0** (the Maven Central `-sources.jar`). Both are dependency-free and run on Java 8. Picked because they are widely used, string-processing code with many branches, like Apache CLI, the one SV-COMP program that stalled.
- **Entry points, fixed now (10 candidates, in this order):**
  1. codec `Soundex.soundex(s)`
  2. codec `Metaphone.metaphone(s)`
  3. codec `DoubleMetaphone.doubleMetaphone(s)`
  4. codec `Caverphone2.encode(s)`
  5. codec `Hex.decodeHex(char[])`
  6. lang3 `NumberUtils.isCreatable(s)`
  7. lang3 `NumberUtils.createNumber(s)`
  8. lang3 `StringEscapeUtils.unescapeJava(s)`
  9. lang3 `WordUtils.wrap(s, 3)`
  10. lang3 `StringUtils.splitByCharacterTypeCamelCase(s)`
- **Driver (same pattern as apachecli):** 8 symbolic `char`s from our `Verifier.nondetChar()`, made into a `String` (or a `char[]` for Hex), then one call to the entry point inside `try { … } catch (Exception e) {}`. Exceptions end the path normally. No other code. Drivers are in `realworld/tasks/<name>/Main.java`.
- **Coverage:** as before, every non-JDK, non-SPF class, so library code counts.
- **Scripts:** `run_one.sh` gets two optional variables, `SV_ROOT` (task folder root) and `LIBSRC` (library source root, added to javac's `-sourcepath` and to JPF's `sourcepath` so prompts can show library lines). Unset, they leave the SV-COMP runs exactly as before.
- **Steps and rules, the same as for SV-COMP:**
  1. **Feasibility, 30 s, version A, seed 99:** a candidate is dropped only if it does not compile or SPF stops with an error before 30 s. This check does not look at stalls.
  2. **Pilot:** version A, pilot seeds 101 and 102 (never reused), 600 s.
  3. **S:** 1% of the median instructions in the pilot (D41); W = T = S, K = 5.
  4. **Qualify:** median of at least 3 stalls (gaps of at least S instructions without new coverage) per 600 s run, as in D13/D42. No lowering of the bar.
  5. **Real runs for qualifying programs:** seeds 1–5, 600 s, versions **A, D, E and C3** (C3 = the best LLM version, Qwen2.5-Coder 7B, shuffled offer and execution counts; C1 and C2 are not repeated). If more than 3 qualify, the first 3 in the order above are used, because of machine time.
- **Reported whatever it shows, including "none qualify".** Results go into separate files (`runs/realworld/…`, `analysis/out/realworld_*`). Table 1 and the apachecli results are not changed.

### D57. D56 result: none of the 10 Apache Commons programs qualifies, because SPF loses the symbolic input (25 Dec 2026, a result)
- **Sources checked:** both source jars match Maven Central's SHA-1. Codec is 72 files and 22,303 lines; Lang is 215 files and 88,086 lines.
- **Regression check:** apachecli, version A, seed 1, 30 s with the changed `run_one.sh` gives the same coverage as before (1,300), so the SV-COMP setup is unchanged (`checks/regress_apachecli_A1`).
- **Feasibility:** all 10 compiled and ran without errors (`checks/realworld_feasibility`).
- **Pilot:** all 20 runs (`pilot/realworld/runs`) ended "finished" within 0.3–4.3 s. Each explored **one path** (SPF statistics: 1 state, 0 constraints). Both seeds gave identical results.
  - Coverage per program: Soundex 158, Metaphone 132, DoubleMetaphone 208, Caverphone2 342, Hex 226, isCreatable 178, createNumber 282, unescapeJava 4,009, WordUtils.wrap 41, camelCase 157.
  - So there are **0 stalls**, and none qualifies under D13.
- **Why (diagnosed in `checks/rw_probe`, not used to pick anything):**
  - SPF keeps no symbolic value through `new String(char[])`. Even `new String(new char[]{c}).charAt(0) == 'A'` explores one path.
  - `Character.isLetter(c)` and `Character.digit` (used by Hex) also lose it.
  - SPF's symbolic-string mode (`symbolic.strings=true`, `string_dp=automata`) runs Soundex: 57 states, finished in 1.5 s. It crashes on DoubleMetaphone with "symbolic method not handled: toUpperCase".
  - The `z3str2` string solver's program is not included in this SPF build.
- **Meaning:** apachecli works only because Java Ranger's authors rewrote Apache CLI to take single `char`s. Unmodified string-processing library code cannot be explored symbolically by this SPF, so the stall question does not even arise there.

### D58. Second attempt beyond SV-COMP: real library code with numeric inputs, Apache Commons Math 3.6.1 (25 Dec 2026, fixed before any run)
- **Why:** D57 failed because SPF cannot keep symbolic **strings**. SPF does keep symbolic **ints**, so integer-input library code is a fair test of whether real libraries produce fixable stalls.
- **Library:** complete, unmodified Apache Commons Math 3.6.1 source (Maven Central `-sources.jar`, SHA-1 checked). Dependency-free, Java 5+.
- **Entry points, fixed now (5, in this order), each with symbolic ints from `Verifier.nondetInt()`, one call inside `try { … } catch (Exception e) {}`:**
  1. `ArithmeticUtils.gcd(a, b)`
  2. `ArithmeticUtils.lcm(a, b)`
  3. `CombinatoricsUtils.binomialCoefficient(n, k)`
  4. `Primes.isPrime(n)`
  5. `Primes.primeFactors(n)`
- **Everything else as D56:** feasibility (30 s), pilot (seeds 101 and 102, 600 s), S = 1% of the pilot median, at least 3 stalls to qualify, then real runs with A, D, E and C3 for up to 3 qualifying programs. Reported whatever it shows.
- **No further attempts after this one** in this round, so we do not keep trying until something qualifies.

### D59. Correction to D56 and D58: the "explored completely" screening step was missing (25 Dec 2026, a correction)
- **What was missed:** the SV-COMP study screened out tasks that plain SPF "explored completely … so they cannot stall" (D11). Only tasks that ran out of time became candidates. D56 and D58 copied D13 and D41 but not this step.
- **Why it matters:** applied mechanically, the D41/D13 rule calls all 10 D56 programs "qualifying". Their runs finished after one path and 3,489–273,043 instructions, so S became 35–2,730 instructions, and every short gap counted as a stall. A finished run has no waiting states, so no chooser has anything to choose.
- **Fix:** `analysis/realworld_stalls.py` applies D11: a program whose pilot runs all finish before the budget is not a candidate. This is the SV-COMP rule, not a new one, and it does not change which program could have been fixable. A finished one-path run has nothing to fix.
- **D57 still stands:** none of the 10 qualifies.

### D60. D58 result: no Commons Math program qualifies, so no real-world program enters the comparison (25 Dec 2026, a result)
- **Source:** `checks/realworld_feasibility/math_*`, `pilot/realworld/runs/math_*`, `analysis/out/realworld_pilot.md`. Commons Math source SHA-1 checked: 990 files, 223,987 lines.
- **Feasibility:** gcd, lcm and binomialCoefficient stopped with an error within 3 s: `UnsatisfiedLinkError: cannot find native java.lang.StrictMath.log`, from `FastMath`'s static initialiser. They are dropped under D58. isPrime and primeFactors ran to the budget.
- **Pilot (seeds 101 and 102, 600 s; every run stopped by the watchdog at about 630 s):**

  | Program | Instructions in 600 s | S | Stalls per run | Median stalls | Qualifies |
  |---|---|---|---|---|---|
  | isPrime | 5,553 / 5,581 | 56 | 2 / 2 | 2 | no |
  | primeFactors | 28,948 / 23,130 | 260 | 3 / 2 | 2.5 | no |

  - **isPrime:** reached its final coverage (2,103) by 2 s, then executed only about 300 instructions in the remaining 628 s. SPF was stuck in the solver (nonlinear `%` on a symbolic int), not choosing badly.
  - **primeFactors:** last gains at 2.3 s on seed 102 and 541.5 s on seed 101.
- **Outcome of D56–D60:** of 15 real-library entry points (Codec, Lang and Math, 334k lines in total):
  - 10 were explored completely along one path, because SPF loses symbolic strings;
  - 3 crashed on an unsupported native;
  - 2 ran but were solver-bound, with fewer than 3 stalls.
  - **None qualifies**, so the A/D/E/C3 comparison was not run on any of them. As fixed in D58, there are no further attempts this round.
- **Meaning:** beyond SV-COMP, this SPF either cannot explore unmodified library code symbolically, or spends its time in the solver rather than in search-order stalls. This supports the paper's finding that fixable stalls are rare, and it is a reason why larger real-world programs need tool support (string solvers, native models) before the chooser question can be studied there.

---

### D61. Extra seeds on apachecli for the poster: seeds 6-20 for A, C3, D and E (28 Dec 2026, fixed before any run; user asked for it)
- **Why:** five seeds per configuration give little statistical power, and no comparison was significant. The user asked for more solid results for the poster.
- **Runs:** versions **A, C3, D, E**, seeds **6-20** (15 new seeds each, 60 runs). Pilot seeds 101/102 and smoke seed 99 are not used.
- **Same as before:** same jar (`build/isec.jar`, built 7 Nov), same task, 600 s, S = W = T = 1.4M, K = 5, Qwen2.5-Coder 7B at temperature 0, the C3 prompt unchanged. Same container layout as D44: C3 alone in a 2-CPU container with LLM warm-up before each run; A, D and E in a 5-CPU container, 3 at a time; both containers at the same time. `real_runs.sh` gets an optional `SEEDS` variable; its default (1-5) is unchanged.
- **Not extended:** C1 and C2 (known prompt defects, D46/D52) and C3-L (too slow on this PC, D55).
- **Analysis, fixed now:**
  - Seeds 1-20 together (20 runs per version), computed on a copy holding only A, C3, D and E, so `apachecli_summary.md` and Table 1 stay unchanged.
  - Equal work = lowest instruction count reached by any of these 80 runs (same rule as before).
  - **Primary comparisons:** RQ1: C3 vs D and C3 vs E at equal work; RQ2: D vs A and E vs A at equal work. Vargha-Delaney A12, two-sided Mann-Whitney, Holm correction over these four.
  - Secondary: the same comparisons at 600 s; the position of the chosen group (as in D52); LLM waiting share.
- **Use:** the paper is not changed. The poster may show these as an extended run, labelled "20 seeds", whatever they show, including no difference.

### D62. Correction: D11 screening missed 35 nested java-ranger-regression tasks; plan to screen them (28 Dec 2026, fixed before any run)
- **Found:** `java-ranger-regression` has 6 task files at the top level and **35 in subfolders**: replace5_eqchk (2), printtokens_eqchk (2), nanoxml_eqchk (3), WBS (4), infusion (13), siena_eqchk (2), alarm (10). D11 screened only the top-level ones (apachecli, loopCharAt, schedule, TCAS_prop1-3), so these 35 were never screened. The other four groups have no nested tasks.
- **Effect on the paper:** the paper's numbers (237 tasks screened, 12 candidates, 1 qualifying) describe what was screened and stay true. But "only one of 12 candidates stalled" does not cover these 35 tasks. To be reported to the user; whether the paper needs a wording change is the authors' decision.
- **Why they matter:** they are apachecli's siblings, Java Ranger / Wang et al. (TSE 2017) versions of SIR programs working on symbolic primitive inputs (e.g. nanoxml 3.6k lines, siena 2.1k lines), the kind of program that stalled.
- **Plan (same rules, no LLM involved):** after the D61 runs finish (to avoid slowing them), screen all 35 with plain SPF exactly as D11 (20 s, seed 101); then one per family as D12 (`prop1`); then the 600 s pilot on seeds 101/102 with S = 1% of median pilot instructions (D41) and the D13 bar (median of at least 3 stalls per run), with D59's screening of completely explored runs and crashes. Qualifying programs get A, C3, D, E with seeds 1-5 (then more if time allows). Reported whatever it shows.

### D63. Deviation in D61: Ollama had switched to the Radeon GPU; first C3 extra runs excluded and rerun on the CPU (28 Dec 2026)
- **Found:** C3 seeds 6 and 7 (D61) made LLM calls of 33.5 s median (7 Nov C3: 11.5 s) and reached only 35M instructions in 600 s (7 Nov: 83-88M), with 13 decisions per run instead of about 30.
- **Cause:** the Ollama server log shows that since mid-December (logs of 15-16 Dec and the server started 20 Dec) Ollama loads the model on the Radeon RX 550X through Vulkan ("offloaded 29/29 layers to GPU"); the 14-15 Dec logs show no GPU load. On this GPU, prompt processing is about 3x slower. The 7 Nov runs (C1-C3, the paper) predate this.
- **Check (28 Dec):** with the model loaded on the CPU (`num_gpu` 0; Ollama reports size_vram = 0), calls with original C3 prompts took 10.4-10.9 s (prompt processing about 7.2 s), in line with 7 Nov.
- **Excluded:** C3 seeds 6, 7 and the stopped seed 8 moved to `runs/excluded_D63/`, not used in any result. Their 26 decisions chose shown position 1 in 18 (69%), noted only as an observation.
- **Fix:** `warmup_llm.sh` with `CPU_ONLY=1` loads the model with `num_gpu` 0 and fails unless size_vram = 0; `real_runs.sh` skips a seed whose warm-up fails. The plug-in and its requests are unchanged (calls reuse the loaded CPU instance). Without CPU_ONLY both scripts behave as before. Rerun: C3 seeds 6-20. A, D, E (no LLM) were not affected and continue.
- **Effect on D55 (Llama 3 8B, run 25 Dec):** those runs were made with the GPU setup. Their timing (25.4 s per call, 77% waiting, 45-51M instructions) is therefore not comparable to the 7 Nov Qwen runs. The paper reports only the Llama position share (58%), which concerns which group was chosen, not speed.
- **Note (A/D/E container):** `real_runs.sh` was edited while the A/D/E container was already running it. After its last run (seed 20, 15:47 UTC) bash read a leftover fragment and exited with a syntax error (exit 2). All 45 A/D/E runs of seeds 6-20 have exit code 0 and ended at the 600 s budget; the error came after them and affects no run. The C3 rerun started after the edit.

### D64. Results of D61: 20 seeds of A, C3, D, E on apachecli_eqchk (28 Dec 2026)
- **Runs:** 80 (20 per configuration), all exit code 0, all ended at the 600 s budget. C3 seeds 6-20: no seed skipped, every warm-up reported size_vram = 0. All 630 C3 replies valid.
- **Analysis:** on a scratch copy containing only A, C3, D, E (D61). Equal-work point = 77,912,715 instructions (C3 seed16). Exact Mann-Whitney is infeasible for 20 vs 20, so p-values are from a 200,000-draw permutation test (`analysis/pvalues_20seeds.py`), with the normal approximation alongside; the two agree within 0.003. Outputs: `analysis/out/apachecli_D61_20seeds_*`.
- **Primary (equal work), A12 / p / Holm over 4:** C3 vs D 0.47 / 0.762 / 0.762; C3 vs E 0.38 / 0.196 / 0.588; D vs A 0.61 / 0.220 / 0.588; E vs A 0.65 / 0.086 / 0.345. None significant. Medians: A 1317, C3 1317, D 1339, E 1317.
- **Secondary (600 s):** C3 vs D 0.34 / 0.088; C3 vs E 0.26 / 0.007 (Holm over the same 4 at 600 s: 0.028); D vs A 0.64 / 0.120; E vs A 0.67 / 0.062. Medians: A 1317, C3 1317, D 1360, E 1389.
- **Positions:** C3 chose shown position 1 in 412 of 630 decisions (65%); seeds 1-5 recomputed as 101/152 (matches the paper), seeds 6-20 311/478 (65%).
- **Waiting:** C3 median 271.9 s of 600 (45%). Per-call median was 8.46 s in seeds 6-20 against 11.46 s in seeds 1-5 (CPU in both, D63); the cause of the faster calls is not established. So the 20-seed waiting share mixes two speeds and is lower than the paper's 57% (seeds 1-5 only).
- **Reading:** same direction as the paper on every comparison; no primary comparison is significant. At 600 s, least-visited (E) beats the LLM (C3), significant after Holm, as a secondary result.

### D65. D62 screening of the 35 nested java-ranger-regression tasks (28 Dec 2026)
- **First attempt (excluded):** all 35 failed to compile, because each family keeps shared code in `impl/` (its .yml lists `impl/` plus `propN/`), which `run_task.sh` did not compile. Kept in `pilot/screen_D62_attempt1_compile_errors/`.
- **Fix:** `run_task.sh` takes an optional `EXTRA_SRC` folder (compiled and added to the sourcepath; unset = unchanged, so earlier screening is unaffected); `screen_D62.sh` sets it to the task's `impl/`. Otherwise identical to D11 (20 s, RandomHeuristic, seed 101, 6 at a time).
- **Result** (`pilot/screen_D62/summary.tsv`): 16 finished (infusion 13, WBS prop1-3), 7 crashed (nanoxml 3, printtokens 2, siena 2; all "Error Z3"), 12 hit the time budget (alarm 9, replace5 2, WBS prop4).
- **Candidates (D12, one per family, prop1, not finished):** alarm/prop1 and replace5_eqchk/prop1. WBS prop1 finished, so WBS has no candidate under D12.
- **Pilot (D41/D13/D59, `scripts/pilot_D62.sh`):** version A, seeds 101 and 102, 600 s; impl/ passed as LIBSRC. replace5_eqchk/prop1 seed 101 explored completely in 36.6 s (13.0M instructions), so under D59 it cannot stall. alarm/prop1: result below.
- **Pilot result** (`analysis/out/D62_pilot.md`, made with `realworld_stalls.py` on a copy): replace5_eqchk/prop1 explored completely on both seeds (36.6 s, 36.7 s; 13.0M instructions), so not a candidate (D11/D59). alarm/prop1 ran to the budget on both seeds but executed only 6.8-6.9M instructions in 600 s (SPF very slow on it); S = 68,785; 2 and 1 stalls, median 1.5 < 3, so it does not qualify (D13).
- **Conclusion:** none of the 35 nested tasks qualifies. With D11, 0 additional programs: apachecli remains the only qualifying SV-COMP Java program among the 272 tasks screened (237 + 35). The paper's "1 of 12 candidates" stays true; counting D62, 1 of 14 candidates.

## Open items
- **D15:** finalise S, T, W and K from the pilot gap distribution.
- **D13:** apply the program-selection rule.
- **Correctness checks:** checks 2 and 3 (random and LLM choosers), and replaying generated tests.
- **Docker image:** rebuild without Kotlin and with the benchmark commit pinned, if a rebuild is needed.
