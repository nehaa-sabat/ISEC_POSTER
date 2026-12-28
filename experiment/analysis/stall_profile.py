"""When does coverage grow in the pilot runs? Per run: time of the last gain,
gains after 10 s / 60 s, and gaps longer than fixed instruction thresholds
(the startup gap before the first program instruction is excluded).

usage: python stall_profile.py <experiment dir> [budget seconds, default 600]
"""
import os
import sys

from stall_analysis import cut_at_budget, read_run


def main(root, budget_s):
    runs_dir = os.path.join(root, "pilot", "stalls", "runs")
    thresholds = [10_000, 100_000, 1_000_000, 10_000_000]
    print("program/seed, covered, last_gain_s, gains_after_10s, gains_after_60s, longest_gap_instr, "
          + ", ".join(f"gaps>={t:,}" for t in thresholds) + ", instr_at_budget")
    for prog in sorted(os.listdir(runs_dir)):
        for seed in sorted(os.listdir(os.path.join(runs_dir, prog))):
            p = os.path.join(runs_dir, prog, seed, "coverage.csv")
            if not os.path.exists(p):
                continue
            events, end = read_run(p)
            inside, stop, _ = cut_at_budget(events, end, budget_s * 1000)
            if not inside:
                continue
            gaps = [b[0] - a[0] for a, b in zip(inside, inside[1:])]   # skip startup gap
            if stop:
                gaps.append(stop[0] - inside[-1][0])                    # censored tail
            print(f"{prog}/{seed}, {inside[-1][2]}, {inside[-1][1] / 1000:.1f}, "
                  f"{sum(1 for e in inside if e[1] > 10_000)}, {sum(1 for e in inside if e[1] > 60_000)}, "
                  f"{max(gaps) if gaps else 0:,}, "
                  + ", ".join(str(sum(1 for g in gaps if g >= t)) for t in thresholds)
                  + f", {stop[0] if stop else 'unknown'}")


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 600)
