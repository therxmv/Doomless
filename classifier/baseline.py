"""Tiny baseline: hashed words + letter groups into logistic regression. Pure Python, portable to Kotlin."""
import csv, math, os, random, re, unicodedata, zlib, time
BITS = 16
def norm(s):
    s = unicodedata.normalize("NFKC", s).lower().replace("ё","е")
    return re.sub(r"['’ʼ`]", "", re.sub(r"#\w+", " ", s))
def feats(s):
    w = re.findall(r"[^\W_]+", norm(s)); out = set()
    for i, x in enumerate(w):
        out.add("w:"+x)
        if i: out.add("b:"+w[i-1]+" "+x)
        p = "<"+x+">"
        for n in (3,4,5):
            for j in range(len(p)-n+1): out.add("c:"+p[j:j+n])
    return [zlib.crc32(f.encode()) & ((1<<BITS)-1) for f in out]
def train(rows, epochs=6, lr=.15, l2=1e-5, seed=1):
    w = [0.0]*(1<<BITS); g = [1e-6]*(1<<BITS); b = 0.0; rnd = random.Random(seed)
    data = [(y, feats(t)) for y, t in rows]
    for _ in range(epochs):
        rnd.shuffle(data)
        for y, f in data:
            k = 1/math.sqrt(len(f) or 1); z = b + k*sum(w[i] for i in f); e = 1/(1+math.exp(-max(-30,min(30,z)))) - y
            b -= .02*e
            for i in f:
                d = e*k + l2*w[i]; g[i] += d*d; w[i] -= lr*d/math.sqrt(g[i])
    return w, b
def prob(m, t):
    f = feats(t); z = m[1] + sum(m[0][i] for i in f)/math.sqrt(len(f) or 1); return 1/(1+math.exp(-max(-30,min(30,z))))
def score(ps, th=.5):
    s = [p for y, p in ps if y]; h = [p for y, p in ps if not y]
    r = f"spoilers caught {sum(p>=th for p in s)}/{len(s)}, " if s else ""
    return r + f"harmless hidden {sum(p>=th for p in h)}/{len(h)}"
if __name__ == "__main__":
    R = [(int(a), l, f, p, t) for a, l, f, p, t in csv.reader(open("train.tsv"), delimiter="\t")]
    rd = lambda n: [(int(a), g, t) for a, g, t in (l.rstrip("\n").split("\t") for l in (open(n) if os.path.exists(n) else []))]
    rnd = random.Random(3)
    sh = R[:]; rnd.shuffle(sh); c = len(sh)//5; m = train([(r[0], r[4]) for r in sh[c:]])
    print("A. random split (flattering, same patterns):", score([(r[0], prob(m, r[4])) for r in sh[:c]]))
    pats = sorted({r[3] for r in R}); rnd.shuffle(pats); res = []
    for k in range(5):
        h = set(pats[k::5]); m = train([(r[0], r[4]) for r in R if r[3] not in h]); res += [(r[0], prob(m, r[4])) for r in R if r[3] in h]
    print("B. unseen patterns:", score(res))
    t0 = time.time(); m = train([(r[0], r[4]) for r in R]); print("train s", round(time.time()-t0, 1))
    W, T = rd("test_written.tsv"), rd("test_real.tsv")
    for th in (.3, .5, .7):
        print(f"threshold {th}\n  C. separately written:", score([(y, prob(m, t)) for y, _, t in W], th))
        for g in ("en","uk","ru"): print("     ", g, score([(y, prob(m, t)) for y, l, t in W if l == g], th))
        print("  D. real Marvel captions:", score([(y, prob(m, t)) for y, g, t in T if g == "marvel"], th), "| real other:", score([(y, prob(m, t)) for y, g, t in T if g == "other"], th))
    print("\nmisses at 0.5:")
    for y, g, t in W + T:
        p = prob(m, t)
        if (p >= .5) != bool(y): print(f"  {'missed ' if y else 'hid    '} {p:.2f} {t[:95]}")
