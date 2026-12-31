"""Copy a subset of the real runs into a separate folder, so results.py, choice_positions.py
and pvalues*.py can be run on exactly the runs a table reports.

The paper (Table 1) uses seeds 1-5 of A, C (paper: C1), C2, C3, D, E. The poster's 20-seed
results use seeds 1-20 of A, C3, D, E. Only coverage.csv and decisions.jsonl are copied,
which is all the analysis scripts read.

usage: python select_seeds.py <experiment dir> <destination dir> <last seed> <version> [version ...]
e.g.   python select_seeds.py .. ../../paper_5seeds 5 A C C2 C3 D E
"""
import os
import shutil
import sys


def main(root, dest, last_seed, versions):
    src = os.path.join(root, "runs", "apachecli")
    for v in versions:
        for s in range(1, last_seed + 1):
            d_in = os.path.join(src, v, f"seed{s}")
            if not os.path.isdir(d_in):
                sys.exit(f"missing run: {d_in}")
            d_out = os.path.join(dest, "runs", "apachecli", v, f"seed{s}")
            os.makedirs(d_out, exist_ok=True)
            for name in ("coverage.csv", "decisions.jsonl"):
                p = os.path.join(d_in, name)
                if os.path.exists(p):
                    shutil.copy2(p, d_out)
    print(f"copied seeds 1-{last_seed} of {' '.join(versions)} to {dest}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4:])
