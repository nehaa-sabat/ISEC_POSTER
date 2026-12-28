"""Stall count for the beyond-SV-COMP pilots (decisions.md D56-D58).

Same rule as the SV-COMP study: S = 1% of the median instructions plain SPF executes
in the budget (D41), a stall is a gap of at least S instructions without new coverage,
counting the final censored gap (D42), and a program qualifies with a median of at
least 3 stalls per run (D13). As in the SV-COMP screening (D11), a program whose runs
finish (explored completely before the budget) cannot stall and is not a candidate (D59).
Reuses read_run / cut_at_budget / gaps from stall_analysis.

usage: python realworld_stalls.py <experiment dir> [budget seconds, default 600]
writes analysis/out/realworld_pilot.md
"""
import os
import statistics
import sys

from stall_analysis import cut_at_budget, gaps, read_run


def main(root, budget_s):
    budget_ms = budget_s * 1000
    runs_dir = os.path.join(root, "pilot", "realworld", "runs")
    lines = ["# Beyond SV-COMP: pilot stall count (version A, seeds 101 and 102)", "",
             "| Program | Outcome per seed | Instructions at stop | S (1% of median) | Stalls per run | "
             "Median stalls | Covered at stop | Qualifies (>= 3) |",
             "|---|---|---|---|---|---|---|---|"]
    for prog in sorted(os.listdir(runs_dir)):
        runs = []
        for seed in sorted(os.listdir(os.path.join(runs_dir, prog))):
            p = os.path.join(runs_dir, prog, seed, "coverage.csv")
            if os.path.exists(p):
                events, end = read_run(p)
                runs.append(cut_at_budget(events, end, budget_ms))
        stops = [stop[0] for _, stop, _ in runs if stop]
        S = max(1, round(0.01 * statistics.median(stops))) if stops else None
        stalls, covered = [], []
        for inside, stop, _ in runs:
            ig, _, tail = gaps(inside, stop)
            stalls.append(sum(1 for g in ig if S and g >= S) + (1 if tail is not None and S and tail[0] >= S else 0))
            covered.append(inside[-1][2] if inside else 0)
        med = statistics.median(stalls) if stalls else 0
        outcomes = [o for _, _, o in runs]
        if outcomes and all(o == "finished" for o in outcomes):
            verdict = "no: explored completely (D11)"
        elif not stops:
            verdict = "pending/killed"
        else:
            verdict = "yes" if med >= 3 else "no"
        lines.append(f"| {prog} | {'/'.join(o for _, _, o in runs)} | {'/'.join(map(str, stops))} | {S} | "
                     f"{'/'.join(map(str, stalls))} | {med} | {'/'.join(map(str, covered))} | "
                     f"{verdict} |")
    text = "\n".join(lines)
    out_dir = os.path.join(root, "analysis", "out")
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "realworld_pilot.md"), "w", encoding="utf-8") as f:
        f.write(text + "\n")
    print(text)


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 600)
