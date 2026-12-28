"""Which offered group did each chooser pick, and which picks led to new coverage? (decisions.md D51)

Each decision is paired with the window_end that follows it. The chosen group is ranked by
size among the offered groups (1 = largest; ties by key, as in StallSearch's offer order), so
the ranks are comparable across versions even when C3 shuffles the order shown to the LLM.
Only decisions inside the budget are counted, as in results.py.

usage: python choice_positions.py <experiment dir> <program> [budget seconds, default 600]
writes analysis/out/<program>_positions.md
"""
import json
import os
import sys
from collections import Counter


def size_rank(offered, chosen):
    order = sorted(offered, key=lambda o: (-o["states"], o["key"]))
    return [o["key"] for o in order].index(chosen["key"]) + 1


def main(root, program, budget_s):
    budget_ms = budget_s * 1000
    base = os.path.join(root, "runs", program)
    lines = [f"# Chosen group by size rank: {program}", "",
             "Rank 1 = largest offered group. Each cell: windows / windows that gained new coverage.", "",
             "| Version | Rank 1 | Rank 2 | Rank 3 | Rank 4 | Rank 5 | Ranks 1-3 | Ranks 4-5 | "
             "Chose the least-visited group | Decisions |",
             "|---|---|---|---|---|---|---|---|---|---|"]
    for v in sorted(os.listdir(base)):
        if v == "A":
            continue
        win, gain = Counter(), Counter()
        least, decisions = 0, 0
        for seed in sorted(os.listdir(os.path.join(base, v))):
            path = os.path.join(base, v, seed, "decisions.jsonl")
            if not os.path.exists(path):
                continue
            pending = None
            with open(path, encoding="utf-8") as f:
                for raw in f:
                    d = json.loads(raw)
                    if d.get("ms", 0) > budget_ms:
                        continue
                    if "decision" in d:
                        pending = None
                        off, ch = d.get("offered", []), d.get("choice", 0)
                        if 1 <= ch <= len(off):
                            decisions += 1
                            chosen = off[ch - 1]
                            least += chosen["hits"] == min(o["hits"] for o in off)
                            pending = size_rank(off, chosen)
                    elif "window_end" in d and pending is not None:
                        win[pending] += 1
                        gain[pending] += d.get("gained", 0) > 0
                        pending = None
        cells = [f"{win[r]} / {gain[r]}" for r in range(1, 6)]
        lo = f"{sum(win[r] for r in (1, 2, 3))} / {sum(gain[r] for r in (1, 2, 3))}"
        hi = f"{sum(win[r] for r in (4, 5))} / {sum(gain[r] for r in (4, 5))}"
        lines.append(f"| {v} | " + " | ".join(cells) + f" | {lo} | {hi} | {least} | {decisions} |")
    text = "\n".join(lines)
    out_dir = os.path.join(root, "analysis", "out")
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, f"{program.replace('/', '__')}_positions.md"), "w", encoding="utf-8") as f:
        f.write(text + "\n")
    print(text)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 600)
