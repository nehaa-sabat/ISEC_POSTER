"""Stage 2 stall analysis for the pilot runs (version A, trigger off).

Reads pilot/stalls/runs/<program>/seed<N>/coverage.csv (rows: instructions,
elapsed_ms, covered; optional last line "# END,instructions,ms,covered,reason")
and reports, per program, the distribution of instruction gaps between coverage
gains and how many long gaps (candidate stalls) each run contains.

Every run is cut at exactly the budget (decisions.md D37): only gains at or
before the budget count. The instruction count at the budget is interpolated
between the logged points on either side; if no point after the budget exists
(run killed without an end record), the final censored gap is not counted.

usage: python stall_analysis.py <experiment dir> [budget seconds, default 600]
"""
import csv
import os
import statistics
import sys


def read_run(path):
    events, end = [], None
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line.startswith("# END"):
                _, ins, ms, cov, reason = line.split(",")
                end = (int(ins), int(ms), int(cov), reason)
            elif line and line[0].isdigit():
                ins, ms, cov = line.split(",")
                events.append((int(ins), int(ms), int(cov)))
    return events, end


def cut_at_budget(events, end, budget_ms):
    """Events within the budget, and (instructions, ms) where the run's
    observation ends: the end record if the run stopped within the budget,
    otherwise the interpolated point at the budget, or None if unknown."""
    inside = [e for e in events if e[1] <= budget_ms]
    if end and end[1] <= budget_ms:
        return inside, (end[0], end[1]), end[3]
    later = [e[:2] for e in events if e[1] > budget_ms]
    if end:
        later.append((end[0], end[1]))
    if not later:
        return inside, None, "killed"
    before = inside[-1][:2] if inside else (0, 0)
    after = min(later, key=lambda p: p[1])
    frac = (budget_ms - before[1]) / max(1, after[1] - before[1])
    return inside, (int(before[0] + frac * (after[0] - before[0])), budget_ms), "budget"


def gaps(events, stop):
    """Instruction and time gaps between consecutive gains, plus the censored
    final gap (last gain to end of observation), or None if unknown."""
    ins_gaps, ms_gaps, prev_i, prev_t = [], [], 0, 0
    for ins, ms, _ in events:
        ins_gaps.append(ins - prev_i)
        ms_gaps.append(ms - prev_t)
        prev_i, prev_t = ins, ms
    tail = (stop[0] - prev_i, stop[1] - prev_t) if stop else None
    return ins_gaps, ms_gaps, tail


def pct(values, p):
    if not values:
        return 0
    s = sorted(values)
    k = min(len(s) - 1, max(0, int(round(p / 100 * (len(s) - 1)))))
    return s[k]


def main(root, budget_s):
    budget_ms = budget_s * 1000
    runs_dir = os.path.join(root, "pilot", "stalls", "runs")
    rows = []
    for prog in sorted(os.listdir(runs_dir)):
        runs = []
        for seed in sorted(os.listdir(os.path.join(runs_dir, prog))):
            p = os.path.join(runs_dir, prog, seed, "coverage.csv")
            if os.path.exists(p):
                events, end = read_run(p)
                inside, stop, outcome = cut_at_budget(events, end, budget_ms)
                runs.append((seed, inside, stop, outcome))
        pooled = []
        for _, inside, stop, _ in runs:
            pooled += gaps(inside, stop)[0]
        s95 = pct(pooled, 95)
        stalls, stall_share, finals, rates = [], [], [], []
        for _, inside, stop, _ in runs:
            ig, mg, tail = gaps(inside, stop)
            long_tail = tail is not None and tail[0] >= s95
            stalls.append(sum(1 for g in ig if g >= s95) + (1 if long_tail else 0))
            if stop:
                stall_ms = sum(t for g, t in zip(ig, mg) if g >= s95) + (tail[1] if long_tail else 0)
                stall_share.append(stall_ms / max(1, stop[1]))
                rates.append(stop[0] / max(1, stop[1]) * 1000)
            finals.append(inside[-1][2] if inside else 0)
        rows.append({
            "program": prog.replace("__", "/"),
            "runs": len(runs),
            "outcomes": "/".join(r[3] for r in runs),
            "gaps": len(pooled),
            "gap_p50": pct(pooled, 50),
            "gap_p90": pct(pooled, 90),
            "S_p95": s95,
            "gap_p99": pct(pooled, 99),
            "gap_max": max(pooled) if pooled else 0,
            "stalls_per_run": "/".join(map(str, stalls)),
            "median_stalls": statistics.median(stalls) if stalls else 0,
            "share_time_stalled": round(statistics.median(stall_share), 2) if stall_share else "",
            "covered_at_budget": "/".join(map(str, finals)),
            "instr_per_s": round(statistics.median(rates)) if rates else "",
        })
    out = os.path.join(root, "pilot", "stalls", "summary.csv")
    with open(out, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)
    for r in rows:
        print(r)
    print("wrote", out)


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 600)
