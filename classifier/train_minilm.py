"""Fine-tunes multilingual MiniLM on train.tsv and scores it on the same tests as baseline.py.
Usage: train_minilm.py <model dir> <output dir> <training file>. Writes scores.json and one final model."""
import os, sys, csv, json, random, re, time, unicodedata, pathlib
import torch, torch.nn as nn
from transformers import AutoModel, AutoTokenizer
SRC, OUT = sys.argv[1], pathlib.Path(sys.argv[2]); OUT.mkdir(parents=True, exist_ok=True)
DEV = "mps" if torch.backends.mps.is_available() else "cpu"
tok = AutoTokenizer.from_pretrained(SRC)
def norm(s):
    s = unicodedata.normalize("NFKC", s).lower().replace("’", "'").replace("ʼ", "'").replace("`", "'")
    return re.sub(r"\s+", " ", re.sub(r"#\w+", " ", s)).strip()
class Clf(nn.Module):
    def __init__(s):
        super().__init__(); s.enc = AutoModel.from_pretrained(SRC, dtype=torch.float32); s.drop = nn.Dropout(.1); s.head = nn.Linear(s.enc.config.hidden_size, 1)
    def forward(s, input_ids, attention_mask):
        h = s.enc(input_ids=input_ids, attention_mask=attention_mask).last_hidden_state
        m = attention_mask.unsqueeze(-1).to(h.dtype); return s.head(s.drop((h * m).sum(1) / m.sum(1).clamp(min=1))).squeeze(-1)
def enc(ts):
    e = tok([norm(t) for t in ts], padding=True, truncation=True, max_length=64, return_tensors="pt"); return e["input_ids"].to(DEV), e["attention_mask"].to(DEV)
def train(rows, seed, epochs=3, lr=3e-5, bs=32):
    random.seed(seed); torch.manual_seed(seed); m = Clf().to(DEV)
    for p in m.enc.embeddings.word_embeddings.parameters(): p.requires_grad = False   # unseen words keep their meaning
    opt = torch.optim.AdamW([p for p in m.parameters() if p.requires_grad], lr=lr, weight_decay=.01)
    n = epochs * ((len(rows) + bs - 1) // bs); sch = torch.optim.lr_scheduler.LambdaLR(opt, lambda i: min((i + 1) / (n * .1), max(0., (n - i) / (n * .9))))
    rows = rows[:]; m.train()
    for _ in range(epochs):
        random.shuffle(rows)
        for i in range(0, len(rows), bs):
            b = rows[i:i + bs]; y = torch.tensor([float(r[0]) for r in b], device=DEV)
            loss = nn.functional.binary_cross_entropy_with_logits(m(*enc([r[1] for r in b])), y * .95 + .025)
            opt.zero_grad(); loss.backward(); nn.utils.clip_grad_norm_(m.parameters(), 1.); opt.step(); sch.step()
    return m.eval()
@torch.no_grad()
def probs(m, ts): return [p for i in range(0, len(ts), 64) for p in torch.sigmoid(m(*enc(ts[i:i + 64]))).cpu().tolist()]
R = [(int(a), l, f, p, t) for a, l, f, p, t in csv.reader(open(sys.argv[3]), delimiter="\t")]
rd = lambda n: [(int(a), g, t) for a, g, t in (l.rstrip("\n").split("\t") for l in (open(n) if os.path.exists(n) else []))]
W, T, Q = rd("test_written.tsv"), rd("test_real.tsv"), rd("test_fresh.tsv"); out = {"oof": [], "runs": []}
pats = sorted({r[3] for r in R}); rnd = random.Random(3); rnd.shuffle(pats)
for k in range(5):
    t0 = time.time(); h = set(pats[k::5]); m = train([(r[0], r[4]) for r in R if r[3] not in h], 10 + k); H = [r for r in R if r[3] in h]
    out["oof"] += [[r[0], r[1], r[2], p, r[4]] for r, p in zip(H, probs(m, [r[4] for r in H]))]; print("fold", k, round(time.time() - t0), "s", flush=True)
for s in (1, 2, 3):
    m = train([(r[0], r[4]) for r in R], s); out["runs"].append({"written": probs(m, [t for *_, t in W]), "real": probs(m, [t for *_, t in T]), "fresh": probs(m, [t for *_, t in Q])}); print("seed", s, flush=True)
    if s == 1: torch.save(m.state_dict(), OUT / "clf.pt")
json.dump(out, open(OUT / "scores.json", "w"), ensure_ascii=False); print("done")
