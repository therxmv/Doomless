"""Cuts the vocabulary to English and Cyrillic, exports ONNX and quantizes to int8.
Usage: shrink.py <model dir> <trained dir> <training file>"""
import sys, re, json, csv, time, pathlib, types
SRC, OUT, DATA = sys.argv[1], pathlib.Path(sys.argv[2]), sys.argv[3]
import torch, numpy as np, onnxruntime as ort
ort.disable_telemetry_events()
from tokenizers import Tokenizer
src = open("train_minilm.py").read().split("R = [(int(a)")[0]          # model and text cleanup only, no training
sys.argv = ["x", SRC, str(OUT)]; ns = {}; exec(src, ns); norm, Clf = ns["norm"], ns["Clf"]
rd = lambda n: [l.rstrip("\n").split("\t") for l in open(n)]
tests = {n: rd(f"test_{n}.tsv") for n in ("fresh", "written", "real") if pathlib.Path(f"test_{n}.tsv").exists()}
m = Clf(); m.load_state_dict(torch.load(OUT / "clf.pt", map_location="cpu", weights_only=True)); m.eval()
full = Tokenizer.from_file(SRC + "/tokenizer.json"); full.no_padding(); full.enable_truncation(64)
J = json.loads(full.to_str()); V = J["model"]["vocab"]
keep = {i for i in range(len(V)) if i < 4} | {a["id"] for a in J["added_tokens"] if a["id"] < len(V)}
words = [w.strip().lower() for w in open("/usr/share/dict/words")]
for e in full.encode_batch(words + [norm(r[4]) for r in csv.reader(open(DATA), delimiter="\t")]): keep |= {i for i in e.ids if i < len(V)}
cyr = re.compile(r"^▁?[а-яёіїєґ'’]+$"); common = re.compile(r"^▁?[a-z]+$")
for i, (t, s) in enumerate(V):
    if cyr.match(t) or (len(t.lstrip("▁")) <= 1) or (common.match(t) and i < 30000): keep.add(i)
keep = sorted(keep); new = {o: n for n, o in enumerate(keep)}
J["model"]["vocab"] = [V[i] for i in keep]; J["model"]["unk_id"] = new[J["model"]["unk_id"]]
J["added_tokens"] = [{**a, "id": new[a["id"]]} for a in J["added_tokens"] if a["id"] in new]
for st in J["post_processor"].get("special_tokens", {}).values(): st["ids"] = [new[i] for i in st["ids"]]
for k in ("sep", "cls"):
    if k in J["post_processor"]: J["post_processor"][k][1] = new[J["post_processor"][k][1]]
json.dump(J, open(OUT / "tokenizer_small.json", "w"), ensure_ascii=False); small = Tokenizer.from_file(str(OUT / "tokenizer_small.json"))
print("vocabulary", len(V), "->", len(keep))
diff = {n: sum([new.get(i) for i in full.encode(norm(r[2])).ids] != small.encode(norm(r[2])).ids for r in rows) for n, rows in tests.items()}
print("test texts split differently after the cut:", diff)
def p_full(ts):
    r = []
    with torch.no_grad():
        for t in ts: ids = torch.tensor([full.encode(norm(t)).ids]); r.append(torch.sigmoid(m(ids, torch.ones_like(ids))).item())
    return np.array(r)
P0 = {n: p_full([r[2] for r in rows]) for n, rows in tests.items()}
we = m.enc.embeddings.word_embeddings; ne = torch.nn.Embedding(len(keep), we.embedding_dim); ne.weight.data = we.weight.data[keep].clone()
m.enc.embeddings.word_embeddings = ne; m.enc.config.vocab_size = len(keep)
class W(torch.nn.Module):
    def __init__(s, m): super().__init__(); s.m = m
    def forward(s, input_ids, attention_mask): return torch.sigmoid(s.m(input_ids, attention_mask))
x = torch.tensor([small.encode("doom takes the crown").ids]); f32 = str(OUT / "clf_f32.onnx"); i8 = str(OUT / "clf_int8.onnx")
torch.onnx.export(W(m), (x, torch.ones_like(x)), f32, input_names=["input_ids", "attention_mask"], output_names=["p"], dynamic_axes={"input_ids": {0: "b", 1: "n"}, "attention_mask": {0: "b", 1: "n"}, "p": {0: "b"}}, dynamo=False, opset_version=17)
from onnxruntime.quantization import quantize_dynamic, QuantType
quantize_dynamic(f32, i8, weight_type=QuantType.QInt8, per_channel=True)
def run(path, ts):
    o = ort.SessionOptions(); o.intra_op_num_threads = 2; s = ort.InferenceSession(path, o, providers=["CPUExecutionProvider"]); r = []; tm = []
    for t in ts:
        i = np.array([small.encode(norm(t)).ids]); t0 = time.perf_counter(); r.append(float(np.ravel(s.run(None, {"input_ids": i, "attention_mask": np.ones_like(i)})[0])[0])); tm.append(time.perf_counter() - t0)
    return np.array(r), 1000 * float(np.median(tm))
for name, path in (("cut, full precision", f32), ("cut, int8", i8)):
    print(f"{name}: {pathlib.Path(path).stat().st_size / 1e6:.1f} MB")
    for n, rows in tests.items():
        p, ms = run(path, [r[2] for r in rows]); d = np.abs(p - P0[n]); y = np.array([int(r[0]) for r in rows])
        a = lambda q: float(np.mean([(u > v) + .5 * (u == v) for u in q[y == 1] for v in q[y == 0]])) if y.any() else float("nan")
        print(f"   {n}: mean change {d.mean():.3f}, max {d.max():.3f}, ranking {a(P0[n]):.3f} -> {a(p):.3f}, {ms:.1f} ms on this Mac")
        if n == "fresh": json.dump(p.tolist(), open(OUT / f"fresh_{'i8' if 'int8' in name else 'f32'}.json", "w"))
print("tokenizer", round((OUT / "tokenizer_small.json").stat().st_size / 1e6, 1), "MB")
