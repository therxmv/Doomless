"""Makes the app's reader for Cyrillic text inside videos from PaddleOCR's eslav_PP-OCRv5_mobile_rec (Apache 2.0;
Russian, Ukrainian, Belarusian, plus Latin letters and digits).

1. Downloads the official Paddle model at a fixed revision and converts it to ONNX with paddle2onnx.
2. Renders Cyrillic lines in several fonts and styles, runs Paddle and the ONNX model on the same input,
   and stops unless both give the same text and nearly the same probabilities.
3. Writes the model and its alphabet into the app, the CTC fixture for OcrTest.kt, and the phone self-test
   (pictures with Cyrillic lines that OcrSelfTestActivity reads the way the service does).

Python 3.12 with: paddlepaddle paddle2onnx onnxruntime huggingface_hub pillow numpy pyyaml
Run from this folder: python eslav.py
"""
import json, math, pathlib, random, shutil, subprocess, sys
import numpy as np, onnxruntime as ort, paddle.inference as pi, yaml
from huggingface_hub import snapshot_download
from PIL import Image, ImageDraw, ImageFilter, ImageFont

REPO, REVISION = "PaddlePaddle/eslav_PP-OCRv5_mobile_rec", "7553801264d3379d8d2e854971989e5e26c22e03"
BUILD = pathlib.Path("build"); PADDLE = BUILD / "eslav"; ONNX = BUILD / "eslav_rec.onnx"
APP = pathlib.Path("../antispoiler/app/src")
# Must match Ocr.kt: PaddleOCR pads short lines to 320 wide; very long lines are squeezed.
HEIGHT, MIN_WIDTH, MAX_WIDTH = 48, 320, 1280

# Invented or harmless lines only; no film plot.
LINES = [
    "Думсдей вже скоро в кіно", "Спойлери до Думсдею тут", "Месники знову разом", "Ми чекали цей фільм два роки",
    "Хто ще не бачив, не дивіться", "Їжак і ґудзик: Є, І, Ї, Ґ", "ЩО ЦЕ БУЛО?", "Пиріжки з вишнею за 5 хвилин",
    "Набір у спортзал до 31 грудня", "Marvel фанати, це для вас", "Когда выйдет новый трейлер?", "Мстители: Судный день",
    "СПОЙЛЕРЫ К ФИЛЬМУ", "Мой кот опять уронил чашку", "Съешь ещё этих мягких булок", "Сёння ў кінатэатры",
    "Доктор Дум у новому костюмі", "ДУМСДЕЙ", "Подивився прем'єру вчора", "Обзор без спойлеров",
]
# English lines for the self-test only: the reader must leave them alone, and they show what reading them again costs.
ENGLISH = [
    "WHEN YOU SEE IT", "CHRISTMAS COUNTDOWN", "THE PERFECT PUZZLE FOR WINTER", "POV: Football in 27/28", "WAIT FOR THE END",
    "Fridge of my dreams", "NEW COLLECTION", "THIS IS YOUR SIGN", "BEST COFFEE IN TOWN", "IMAX", "SALE 50% OFF",
    "how it started vs how it's going", "LIMITED EDITION", "TRY NOT TO LAUGH", "BUY 1 GET 1 FREE",
]
FONTS = [f"/System/Library/Fonts/Supplemental/{n}" for n in (
    "Arial.ttf", "Arial Bold.ttf", "Arial Black.ttf", "Arial Narrow Bold.ttf", "Times New Roman.ttf", "Courier New Bold.ttf",
    "Verdana.ttf", "Georgia.ttf", "Trebuchet MS.ttf", "Impact.ttf")] + ["/System/Library/Fonts/Helvetica.ttc", "/System/Library/Fonts/SFNS.ttf"]


def download_and_convert():
    snapshot_download(REPO, revision=REVISION, local_dir=PADDLE)
    if not ONNX.exists():
        subprocess.run(["paddle2onnx", "--model_dir", PADDLE, "--model_filename", "inference.json", "--params_filename", "inference.pdiparams",
                        "--save_file", ONNX, "--opset_version", "14", "--enable_onnx_checker", "True"], check=True)
    alphabet = yaml.safe_load(open(PADDLE / "inference.yml"))["PostProcess"]["character_dict"]
    alphabet = [str(c) for c in alphabet]
    assert all(len(c) == 1 and not c.isspace() for c in alphabet), "one character per line, no spaces"
    return alphabet


def background(w, h, rng):
    """A blurry, colourful picture, like a frame of video."""
    noise = Image.fromarray(rng.integers(0, 256, (max(2, h // 24), max(2, w // 24), 3), dtype=np.uint8)).resize((w, h), Image.BICUBIC)
    return noise.filter(ImageFilter.GaussianBlur(6))


def draw(img, xy, text, font, style):
    d = ImageDraw.Draw(img)
    if style == 0: d.text(xy, text, font=font, fill="white")
    elif style == 1: d.text(xy, text, font=font, fill="black")
    elif style == 2: d.text(xy, text, font=font, fill="white", stroke_width=max(2, font.size // 14), stroke_fill="black")
    else:
        d.text((xy[0] + 3, xy[1] + 3), text, font=font, fill=(0, 0, 0)); d.text(xy, text, font=font, fill=(255, 221, 0))


def line_image(text, font_path, style, rng):
    font = ImageFont.truetype(font_path, int(rng.integers(34, 72)))
    l, t, r, b = font.getbbox(text, stroke_width=4)
    pad_x, pad_y = int(rng.integers(4, 20)), int((b - t) * rng.uniform(0.08, 0.3))
    w, h = r - l + 2 * pad_x, b - t + 2 * pad_y
    img = {0: Image.new("RGB", (w, h), (20, 24, 30)), 1: Image.new("RGB", (w, h), (245, 245, 240))}.get(style) or background(w, h, rng)
    draw(img, (pad_x - l, pad_y - t), text, font, style)
    return img


def prepare(img):
    """PaddleOCR's resize_norm_img for one line: height 48, width kept in proportion, BGR, -1..1, padded with 0 on the right."""
    w, h = img.size
    rw = min(MAX_WIDTH, math.ceil(HEIGHT * w / h))
    bgr = np.asarray(img.convert("RGB").resize((rw, HEIGHT), Image.BILINEAR), dtype=np.float32)[:, :, ::-1]
    x = np.zeros((1, 3, HEIGHT, max(MIN_WIDTH, rw)), np.float32)
    x[0, :, :, :rw] = (bgr.transpose(2, 0, 1) / 255 - 0.5) / 0.5
    return x


def decode(probs, alphabet):
    """CTC: best class per step, repeats merged, blanks (0) dropped. Class n is alphabet[n - 1]; the last class is a space."""
    best = probs.argmax(1); chars, conf = [], []
    for i, k in enumerate(best):
        if k != 0 and (i == 0 or k != best[i - 1]):
            chars.append(" " if k == len(alphabet) + 1 else alphabet[k - 1]); conf.append(probs[i, k])
    return "".join(chars).strip(), float(np.mean(conf)) if conf else 0.0


def edits(a, b):
    row = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, row[0] = row[0], i
        for j, cb in enumerate(b, 1): prev, row[j] = row[j], min(row[j] + 1, row[j - 1] + 1, prev + (ca != cb))
    return row[-1]


def main():
    alphabet = download_and_convert()
    config = pi.Config(str(PADDLE / "inference.json"), str(PADDLE / "inference.pdiparams")); config.disable_gpu()
    paddle = pi.create_predictor(config)
    session = ort.InferenceSession(str(ONNX), providers=["CPUExecutionProvider"])

    def run_paddle(x):
        h = paddle.get_input_handle(paddle.get_input_names()[0]); h.reshape(x.shape); h.copy_from_cpu(x); paddle.run()
        return paddle.get_output_handle(paddle.get_output_names()[0]).copy_to_cpu()[0]

    rng = np.random.default_rng(7)
    worst, differ, exact, errors, chars, fixture = 0.0, 0, 0, 0, 0, []
    for n, text in enumerate(LINES):
        for style in range(4):
            font = FONTS[(n + style * 5) % len(FONTS)]
            x = prepare(line_image(text, font, style, rng))
            p, o = run_paddle(x), session.run(None, {"x": x})[0][0]
            worst = max(worst, float(np.abs(p - o).max()))
            (got, conf), (want, _) = decode(o, alphabet), decode(p, alphabet)
            differ += got != want; exact += got == text; errors += edits(got, text); chars += len(text)
            if got != text: print(f"  {pathlib.Path(font).stem:18} style {style}: {got!r} ({conf:.2f}) for {text!r}")
            if style == n % 4 and len(fixture) < 12:
                steps = [[i, k, round(float(v), 4)] for i, row in enumerate(o) for k, v in enumerate(row) if v >= 1e-3]
                fixture.append({"text": got, "confidence": round(conf, 4), "steps": len(o), "classes": o.shape[1], "probs": steps})
    total = len(LINES) * 4
    print(f"Paddle vs ONNX on {total} lines: largest probability difference {worst:.2e}, texts that differ {differ}")
    print(f"Against the true text: {exact}/{total} exact, {errors}/{chars} characters wrong ({100 * errors / chars:.1f}%)")
    if differ or worst > 1e-3: sys.exit("The ONNX model doesn't match Paddle")

    assets = APP / "main/assets/ocr"; assets.mkdir(parents=True, exist_ok=True)
    shutil.copy(ONNX, assets / "eslav_rec.onnx")
    (assets / "eslav_dict.txt").write_text("\n".join(alphabet) + "\n", encoding="utf-8")
    (assets / "LICENSE.txt").write_text(
        f"Doomless reads Cyrillic text in videos with PaddleOCR's {REPO.split('/')[1]} (https://huggingface.co/{REPO},\n"
        f"revision {REVISION}), licensed under Apache License 2.0. Changes: converted to ONNX with paddle2onnx.\n\n"
        + (APP / "main/assets/smart/LICENSE.txt").read_text().split("\n\n", 1)[1], encoding="utf-8")
    with open(APP / "test/resources/ctc.jsonl", "w", encoding="utf-8") as f:
        for row in fixture: f.write(json.dumps(row, ensure_ascii=False) + "\n")
    write_self_test(rng)
    print("model", round(ONNX.stat().st_size / 1e6, 2), "MB,", len(alphabet), "characters,", len(fixture), "CTC fixtures")


def write_self_test(rng):
    """Phone-sized pictures for OcrSelfTestActivity: four with the Cyrillic and mixed lines above, three with English lines.
    selftest.tsv: picture, line, and "cyr" or "en"."""
    out = APP / "debug/assets/ocr"; out.mkdir(parents=True, exist_ok=True)
    rows, order = [], list(LINES); random.Random(3).shuffle(order)
    for s in range(7):
        img = background(1080, 1920, rng); y = 300
        texts = order[s * 5:s * 5 + 5] if s < 4 else ENGLISH[(s - 4) * 5:(s - 3) * 5]
        for i, text in enumerate(texts):
            font = ImageFont.truetype(FONTS[(s * 5 + i) % len(FONTS)], int(rng.integers(44, 76)))
            l, t, r, b = font.getbbox(text)
            if r - l > 1000: font = ImageFont.truetype(font.path, int(font.size * 1000 / (r - l))); l, t, r, b = font.getbbox(text)
            x = (1080 - (r - l)) // 2
            if (s + i) % 2: ImageDraw.Draw(img).rectangle((x - 16, y - 10, x + r - l + 16, y + b - t + 14), fill=(250, 250, 250))
            draw(img, (x - l, y - t), text, font, 1 if (s + i) % 2 else 2 + i % 2)
            rows.append(f"screen{s}.jpg\t{text}\t{'cyr' if s < 4 else 'en'}"); y += int(rng.integers(220, 300))
        img.save(out / f"screen{s}.jpg", quality=88)
    (out / "selftest.tsv").write_text("\n".join(rows) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
