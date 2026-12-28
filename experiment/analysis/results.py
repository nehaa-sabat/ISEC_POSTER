"""Results for the real runs (decisions.md D42-D44).

Reads runs/<program>/<version>/seed<N>/{coverage.csv,decisions.jsonl}. Every run is
cut at the budget (D37). Per run it reports coverage at the budget, coverage at an
equal instruction count (the lowest any run reached), and for stall versions the
number of interventions, the share of focus windows that ended in a gain, code
gained per window, instructions from a trigger to the next new coverage, and LLM
waiting time. Per version it reports medians and Vargha-Delaney A12 effect sizes
(probability that a run of the first version beats a run of the second; 0.5 = no
difference).

usage: python results.py <experiment dir> <program> [budget seconds, default 600]
"""
import csv
import json
import os
import statistics
import sys

from stall_analysis import cut_at_budget, read_run


def covered_at_instr(events, x):
    c = 0
    for ins, _, cov in events:
        if ins > x:
            break
        c = cov
    return c


def read_decisions(path, budget_ms):
    triggers, windows = [], []
    if not os.path.exists(path):
        return triggers, windows
    with open(path, encoding="utf-8") as f:
        for line in f:
            d = json.loads(line)
            if d.get("ms", 0) > budget_ms:
                continue
            (triggers if "decision" in d else windows).append(d)
    return triggers, windows


def a12(xs, ys):
    if not xs or not ys:
        return float("nan")
    wins = sum((x > y) + 0.5 * (x == y) for x in xs for y in ys)
    return wins / (len(xs) * len(ys))


def main(root, program, budget_s):
    budget_ms = budget_s * 1000
    base = os.path.join(root, "runs", program)
    runs = []
    for v in sorted(os.listdir(base)):
        for seed in sorted(os.listdir(os.path.join(base, v))):
            d = os.path.join(base, v, seed)
            cov_path = os.path.join(d, "coverage.csv")
            if not os.path.exists(cov_path):
                continue
            events, end = read_run(cov_path)
            inside, stop, outcome = cut_at_budget(events, end, budget_ms)
            triggers, windows = read_decisions(os.path.join(d, "decisions.jsonl"), budget_ms)
            to_next = []
            for t in triggers:
                nxt = [e[0] for e in inside if e[0] > t["instr"]]
                if nxt:
                    to_next.append(nxt[0] - t["instr"])
            waits = [t.get("latency_ms", 0) for t in triggers]
            runs.append({
                "version": v, "seed": seed, "outcome": outcome,
                "covered_at_budget": inside[-1][2] if inside else 0,
                "instr_at_budget": stop[0] if stop else "",
                "instr_per_s": round(stop[0] / max(1, stop[1]) * 1000) if stop else "",
                "last_gain_s": round(inside[-1][1] / 1000, 1) if inside else "",
                "triggers": len(triggers),
                "valid_choices": sum(1 for t in triggers if t.get("status") == "ok"),
                "windows": len(windows),
                "windows_gain": sum(1 for w in windows if w.get("reason") == "gain"),
                "code_gained_in_windows": sum(w.get("gained", 0) for w in windows),
                "triggers_with_later_gain": len(to_next),
                "median_instr_to_next_gain": statistics.median(to_next) if to_next else "",
                "llm_wait_s": round(sum(waits) / 1000, 1),
                "median_llm_wait_s": round(statistics.median(waits) / 1000, 2) if v.startswith("C") and waits else "",
                "_events": inside,
            })

    reached = [r["instr_at_budget"] for r in runs if r["instr_at_budget"] != ""]
    x_equal = min(reached) if reached else 0
    for r in runs:
        r["covered_at_equal_instr"] = covered_at_instr(r["_events"], x_equal)

    out_dir = os.path.join(root, "analysis", "out")
    os.makedirs(out_dir, exist_ok=True)
    fields = [k for k in runs[0] if not k.startswith("_")]
    with open(os.path.join(out_dir, f"{program.replace('/', '__')}_runs.csv"), "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=fields, extrasaction="ignore")
        w.writeheader()
        w.writerows(runs)

    by_v = {}
    for r in runs:
        by_v.setdefault(r["version"], []).append(r)
    lines = [f"# Results: {program}", "",
             f"Budget {budget_s} s; equal-instruction point = {x_equal:,} instructions (lowest reached by any run).", "",
             "| Version | Runs | Coverage at budget, median (min-max) | Coverage at equal instr., median | "
             "Triggers, median | Windows with gain / windows | LLM wait (s), median | Instr/s, median |",
             "|---|---|---|---|---|---|---|---|"]
    for v in sorted(by_v):
        rs = by_v[v]
        cb = [r["covered_at_budget"] for r in rs]
        ce = [r["covered_at_equal_instr"] for r in rs]
        ips = [r["instr_per_s"] for r in rs if r["instr_per_s"] != ""]
        lines.append(f"| {v} | {len(rs)} | {statistics.median(cb)} ({min(cb)}-{max(cb)}) | {statistics.median(ce)} | "
                     f"{statistics.median([r['triggers'] for r in rs])} | "
                     f"{sum(r['windows_gain'] for r in rs)} / {sum(r['windows'] for r in rs)} | "
                     f"{statistics.median([r['llm_wait_s'] for r in rs])} | "
                     f"{statistics.median(ips) if ips else ''} |")
    lines += ["", "Effect sizes (A12: chance a run of the first version beats a run of the second; 0.5 = no difference)", "",
              "| Comparison | Coverage at budget | Coverage at equal instr. | Share of windows with gain |", "|---|---|---|---|"]

    def share(r):
        return r["windows_gain"] / r["windows"] if r["windows"] else 0.0

    for a, b in [("C", "D"), ("C", "E"), ("C", "A"), ("C2", "D"), ("C2", "E"), ("C2", "A"), ("C2", "C"),
                 ("C3", "D"), ("C3", "E"), ("C3", "A"), ("C3", "C2"),
                 ("D", "A"), ("E", "A")]:
        if a in by_v and b in by_v:
            ra, rb = by_v[a], by_v[b]
            sw = f"{a12([share(r) for r in ra], [share(r) for r in rb]):.2f}" if b != "A" else "n/a"
            lines.append(f"| {a} vs {b} | {a12([r['covered_at_budget'] for r in ra], [r['covered_at_budget'] for r in rb]):.2f} | "
                         f"{a12([r['covered_at_equal_instr'] for r in ra], [r['covered_at_equal_instr'] for r in rb]):.2f} | {sw} |")
    text = "\n".join(lines)
    with open(os.path.join(out_dir, f"{program.replace('/', '__')}_summary.md"), "w", encoding="utf-8") as f:
        f.write(text + "\n")
    print(text)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 600)
