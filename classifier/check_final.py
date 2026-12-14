"""Scores model/ (the shrunk file itself) at the fixed cutoff and lists every mistake."""
import json, os, re, unicodedata, numpy as np, onnxruntime as ort
from tokenizers import Tokenizer
ort.disable_telemetry_events(); CUT = .891
t = Tokenizer.from_file("model/tokenizer.json"); s = ort.InferenceSession("model/classifier.onnx", providers=["CPUExecutionProvider"])
def norm(x):
    x = unicodedata.normalize("NFKC", x).lower().replace("’", "'").replace("ʼ", "'").replace("`", "'"); return re.sub(r"\s+", " ", re.sub(r"#\w+", " ", x)).strip()
def p(x): i = np.array([t.encode(norm(x)).ids]); return float(np.ravel(s.run(None, {"input_ids": i, "attention_mask": np.ones_like(i)})[0])[0])
res = {}
for n in ("fresh", "written", "real"):
    if not os.path.exists(f"test_{n}.tsv"): continue
    R = [(l.rstrip("\n").split("\t")) for l in open(f"test_{n}.tsv")]; P = [p(r[2]) for r in R]; res[n] = P
    for g in (("marvel", "other") if n == "real" else ("all",)):
        z = [(r[0] == "1", q >= CUT) for r, q in zip(R, P) if g in ("all", r[1])]
        print(n, g, "caught", sum(h for y, h in z if y), "/", sum(y for y, _ in z), "| harmless hidden", sum(h for y, h in z if not y), "/", sum(not y for y, _ in z))
    for r, q in zip(R, P):
        if (q >= CUT) != (r[0] == "1"): print("    missed" if r[0] == "1" else "    hid   ", f"{q:.2f}", r[2][:90])
json.dump(res, open("model/test_scores.json", "w"))
