"""Two-sided Mann-Whitney p-values for each comparison, exact (all splits of the runs) and
normal approximation with tie and continuity correction (what scipy uses when there are ties).
Usage: python pvalues.py out/apachecli_runs.csv"""
import csv, itertools, math, sys

rows = list(csv.DictReader(open(sys.argv[1], encoding="utf-8")))
data = {}
for r in rows:
    data.setdefault(r["version"], {"budget": [], "equal": []})
    data[r["version"]]["budget"].append(int(r["covered_at_budget"]))
    data[r["version"]]["equal"].append(int(r["covered_at_equal_instr"]))


def u_stat(x, y):
    return sum((a > b) + 0.5 * (a == b) for a in x for b in y)


def exact_p(x, y):
    pooled = x + y
    n = len(x)
    mean = len(x) * len(y) / 2
    obs = abs(u_stat(x, y) - mean)
    hits = total = 0
    for idx in itertools.combinations(range(len(pooled)), n):
        xs = [pooled[i] for i in idx]
        ys = [pooled[i] for i in range(len(pooled)) if i not in idx]
        total += 1
        hits += abs(u_stat(xs, ys) - mean) >= obs - 1e-9
    return hits / total


def approx_p(x, y):
    n1, n2 = len(x), len(y)
    pooled = sorted(x + y)
    N = n1 + n2
    ties = {}
    for v in pooled:
        ties[v] = ties.get(v, 0) + 1
    tie_term = sum(t ** 3 - t for t in ties.values())
    sd = math.sqrt(n1 * n2 / 12 * ((N + 1) - tie_term / (N * (N - 1))))
    u = u_stat(x, y)
    d = abs(u - n1 * n2 / 2) - 0.5
    z = max(d, 0) / sd
    return math.erfc(z / math.sqrt(2))


pairs = [("C", "D"), ("C", "E"), ("C", "A"), ("C2", "D"), ("C2", "E"), ("C2", "A"),
         ("C3", "D"), ("C3", "E"), ("C3", "A"), ("D", "A"), ("E", "A")]
for metric in ("budget", "equal"):
    print(f"\n== coverage at {metric} ==")
    print("pair      A12   p_exact  p_approx")
    for a, b in pairs:
        x, y = data[a][metric], data[b][metric]
        a12 = u_stat(x, y) / (len(x) * len(y))
        print(f"{a:>3} vs {b:<3} {a12:.2f}   {exact_p(x, y):.3f}    {approx_p(x, y):.3f}")
