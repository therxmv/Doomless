"""Puts model/ into the Android app and writes the fixtures that prove the Kotlin port gives the same result.
Run after shrink.py: python export_app.py"""
import csv, json, re, shutil, unicodedata, pathlib
from tokenizers import Tokenizer
APP = pathlib.Path("../antispoiler/app/src"); A = APP / "main/assets/smart"; A.mkdir(parents=True, exist_ok=True)
t = Tokenizer.from_file("model/tokenizer.json"); J = json.load(open("model/tokenizer.json"))
def norm(x):
    x = unicodedata.normalize("NFKC", x).lower().replace("’", "'").replace("ʼ", "'").replace("`", "'"); return re.sub(r"\s+", " ", re.sub(r"#\w+", " ", x)).strip()
# id = line number
(A / "vocab.txt").write_text("\n".join(f"{p}\t{s!r}" for p, s in J["model"]["vocab"] if "\n" not in p), encoding="utf-8")
assert not any("\n" in p or "\t" in p for p, _ in J["model"]["vocab"])
# What the original tokenizer still changes after our own cleanup, one character at a time
rows = []
for c in range(0x20, 0x110000):
    ch = chr(c)
    if 0xD800 <= c < 0xE000 or unicodedata.normalize("NFKC", ch).lower() != ch: continue
    n = t.normalizer.normalize_str(ch)
    if n != ch: rows.append(f"{c:x}\t" + " ".join(f"{ord(k):x}" for k in n))
(A / "chars.txt").write_text("\n".join(rows)); shutil.copy("model/classifier.onnx", A / "model.onnx")
texts = [r[4] for r in csv.reader(open("train_v2.tsv"), delimiter="\t")] + [l.rstrip("\n").split("\t")[2] for n in ("fresh", "written", "names") for l in open(f"test_{n}.tsv")]
texts += ["DO0MSDAY 🦸🏼‍♀️ 💚⏳ #tag", "𝐀𝐯𝐞𝐧𝐠𝐞𝐫𝐬 ﬁnal ½ № 5", "日本語 عربي ไทย", "naïve café ＦＵＬＬ", "p'ять п’ять пʼять", "a" * 90, "x​z y　w", "☠️☠️☠️ RIP", " ".join(["very"] * 100), "ǅ İstanbul ß", "é й"]
(APP / "test/resources").mkdir(exist_ok=True)
with open(APP / "test/resources/tokens.jsonl", "w") as f:
    for x in texts: f.write(json.dumps({"text": x, "ids": t.encode(norm(x)).ids}, ensure_ascii=False) + "\n")
D = APP / "debug/assets/smart"; D.mkdir(parents=True, exist_ok=True); P = json.load(open("model/test_scores.json"))
(D / "selftest.tsv").write_text("\n".join(f"{p:.4f}\t{l.split(chr(9))[2]}" for n in ("fresh", "written") for p, l in zip(P[n], open(f"test_{n}.tsv").read().rstrip(chr(10)).split(chr(10)))))
print(len(rows), "character rules,", len(texts), "fixtures"); print([(p.name, round(p.stat().st_size / 1e6, 2)) for p in A.iterdir()])
