"""D61 primary/secondary tests on seeds 1-20 (A, C3, D, E). Exact enumeration is infeasible
for 20 vs 20, so: normal approximation (tie + continuity corrected, as pvalues.py) and a
200,000-draw random permutation test. Holm over the 4 primary comparisons (equal work)."""
import csv, math, random, sys
sys.path.insert(0, sys.argv[2])
rows = list(csv.DictReader(open(sys.argv[1], encoding="utf-8")))
data = {}
for r in rows:
    d = data.setdefault(r["version"], {"budget": [], "equal": []})
    d["budget"].append(int(r["covered_at_budget"])); d["equal"].append(int(r["covered_at_equal_instr"]))
def u(x, y): return sum((a > b) + 0.5 * (a == b) for a in x for b in y)
def approx(x, y):
    n1, n2 = len(x), len(y); N = n1 + n2; t = {}
    for v in x + y: t[v] = t.get(v, 0) + 1
    tt = sum(c**3 - c for c in t.values())
    sd = math.sqrt(n1*n2/12*((N+1) - tt/(N*(N-1))))
    z = max(abs(u(x, y) - n1*n2/2) - 0.5, 0) / sd
    return math.erfc(z/math.sqrt(2))
def perm(x, y, n=200000, seed=1):
    rng = random.Random(seed); p = x + y; m = len(x)*len(y)/2; obs = abs(u(x, y) - m); h = 0
    for _ in range(n):
        rng.shuffle(p); h += abs(u(p[:len(x)], p[len(x):]) - m) >= obs - 1e-9
    return (h + 1)/(n + 1)
pairs = [("C3","D"), ("C3","E"), ("D","A"), ("E","A")]
for metric in ("equal", "budget"):
    print(f"\n== coverage at {metric} ==  n per config:", {k: len(v[metric]) for k, v in data.items()})
    res = []
    for a, b in pairs:
        x, y = data[a][metric], data[b][metric]
        res.append((a, b, u(x, y)/(len(x)*len(y)), approx(x, y), perm(x, y)))
    order = sorted(range(4), key=lambda i: res[i][4]); holm = [0]*4; run = 0
    for k, i in enumerate(order):
        run = max(run, min(1, (4-k)*res[i][4])); holm[i] = run
    print("pair       A12   p_perm  p_approx  p_Holm(perm)")
    for i, (a, b, A, pa, pp) in enumerate(res):
        print(f"{a:>3} vs {b:<3} {A:.2f}   {pp:.3f}   {pa:.3f}     {holm[i]:.3f}")
