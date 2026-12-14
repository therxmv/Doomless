"""Same rules for both models: the cutoff comes only from unseen training patterns, then is applied to the tests."""
import os, sys, csv, json, random
import baseline as B
O = json.load(open(sys.argv[1]))
rd = lambda n: [(int(a), g, t) for a, g, t in (l.rstrip("\n").split("\t") for l in (open(n) if os.path.exists(n) else []))]
W, T, Q = rd("test_written.tsv"), rd("test_real.tsv"), rd("test_fresh.tsv")
R = [(int(a), l, f, p, t) for a, l, f, p, t in csv.reader(open(sys.argv[2]), delimiter="\t")]
pats = sorted({r[3] for r in R}); random.Random(3).shuffle(pats); oof = []
for k in range(5):
    h = set(pats[k::5]); m = B.train([(r[0], r[4]) for r in R if r[3] not in h]); oof += [(r[0], B.prob(m, r[4])) for r in R if r[3] in h]
runs = []
for s in (1, 2, 3):
    m = B.train([(r[0], r[4]) for r in R], seed=s); runs.append({"written": [B.prob(m, t) for *_, t in W], "real": [B.prob(m, t) for *_, t in T], "fresh": [B.prob(m, t) for *_, t in Q]})
def auc(ps):
    s = [p for y, p in ps if y]; h = [p for y, p in ps if not y]; return sum((a > b) + .5 * (a == b) for a in s for b in h) / len(s) / len(h)
def cut(ps, keep): s = sorted(p for y, p in ps if y); return s[int(len(s) * (1 - keep))]
for name, oo, rs in (("small model", oof, runs), ("MiniLM", [(r[0], r[3]) for r in O["oof"]], O["runs"])):
    print(f"\n== {name}: ranking quality, unseen patterns {auc(oo):.3f}, written " + " ".join(f"{auc([(y, p) for (y, *_), p in zip(W, r['written'])]):.3f}" for r in rs) + ", FRESH " + " ".join(f"{auc([(y, p) for (y, *_), p in zip(Q, r['fresh'])]):.3f}" for r in rs))
    for keep in (.90, .95, .98):
        c = cut(oo, keep); print(f" cutoff {c:.3f} (keeps {keep:.0%} of unseen patterns, hides {sum(p >= c for y, p in oo if not y)}/{sum(not y for y, _ in oo)} harmless)")
        for r in rs:
            w = [(y, g, p >= c) for (y, g, _), p in zip(W, r["written"])]; q = [(g, p >= c) for (_, g, _), p in zip(T, r["real"])]
            z = [(y, g, p >= c) for (y, g, _), p in zip(Q, r["fresh"])]
            print("   FRESH caught", f"{sum(h for y, _, h in z if y)}/40", " ".join(f"{l} {sum(h for y, g, h in z if y and g == l)}" for l in ("en", "uk", "ru")), f"hidden {sum(h for y, _, h in z if not y)}/40", end=" || old")
            print("   caught", f"{sum(h for y, _, h in w if y)}/36", " ".join(f"{l} {sum(h for y, g, h in w if y and g == l)}" for l in ("en", "uk", "ru")), "| harmless hidden", f"{sum(h for y, _, h in w if not y)}/36", "| real Marvel hidden", f"{sum(h for g, h in q if g == 'marvel')}/19", "| real other", f"{sum(h for g, h in q if g == 'other')}/28")
c = cut([(r[0], r[3]) for r in O["oof"]], .95); print("\nMiniLM run 1 mistakes at the 95% cutoff")
for rows, key in ((Q, "fresh"), (T, "real")):
    for (y, g, t), p in zip(rows, O["runs"][0][key]):
        if (p >= c) != bool(y): print("  missed" if y else "  hid   ", f"{p:.2f}", t[:100])
