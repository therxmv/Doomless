"""The finished Doomless logo (Fading D): python3 logo/build_final.py  -> logo/doomless/"""
import math, pathlib, shutil, subprocess
from build import f, word
OUT = pathlib.Path(__file__).parent / "doomless"
# Doctor Doom's cloak and steel. MINT is the cloak made readable on dark.
CLOAK, MINT, INK, STEEL, WHITE = "#14573A", "#4FBF87", "#0B1F16", "#E3E9E6", "#FFFFFF"
R = 106
# each slat is about 0.63 of the one before it; the small cut has fewer slats and wider gaps
FULL = [(60, 11), (38, 11), (24, 11), (15, 11), (9.5, 0)]
SMALL = [(66, 18), (40, 18), (24, 18), (14, 0)]

def slats(spec, ox=0.0, oy=0.0, k=1.0):
    """Paths of the D, its box centred on (ox, oy), scaled by k."""
    W = sum(a + b for a, b in spec); bowl = W - R; out = []; x = 0
    X = lambda v: f(ox + (v - W/2)*k); Y = lambda v: f(oy + v*k); r = f(R*k)
    h = lambda v: math.sqrt(max(0, R*R - max(0, v - bowl)**2))
    for w, g in spec:
        a, b = x, x + w; ha, hb = h(a), h(b)
        if b <= bowl: out.append(f"M{X(a)} {Y(-R)}H{X(b)}V{Y(R)}H{X(a)}Z")
        else:
            start = f"M{X(a)} {Y(-ha)}" + (f"H{X(bowl)}" if a < bowl else "")
            side = f"V{Y(hb)}" if hb > .01 else ""
            end = f"A{r} {r} 0 0 1 " + (f"{X(bowl)} {Y(R)}H{X(a)}Z" if a < bowl else f"{X(a)} {Y(ha)}Z")
            out.append(start + f"A{r} {r} 0 0 1 {X(b)} {Y(-hb)}" + side + end)
        x = b + g
    return out, W*k
def p(d, c): return f'<path fill="{c}" fill-rule="evenodd" d="{"".join(d)}"/>'
def svg(path, w, h, body, title="Doomless"):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {f(w)} {f(h)}" width="{f(w)}" height="{f(h)}" role="img" aria-labelledby="t">\n  <title id="t">{title}</title>\n  {body}\n</svg>\n')
def shift(d, dx, dy):
    import re
    out = []; n = {"M": 2, "H": 1, "V": 1, "A": 7, "L": 2, "Z": 0}
    for c, args in re.findall(r"([MHVALZ])([^MHVALZ]*)", d):
        v = [float(t) for t in re.findall(r"-?\d*\.?\d+", args)]; assert len(v) == n[c], (c, v)
        if c == "H": v[0] += dx
        elif c == "V": v[0] += dy
        elif v: v[-2] += dx; v[-1] += dy
        out.append(c + " ".join(f(t) for t in v))
    return "".join(out)

if __name__ == "__main__":
    for part in ("svg", "png", "android"): shutil.rmtree(OUT/part, ignore_errors=True)
    w0 = word(0); letters = w0.d; WW = w0.x
    # wordmark: ascender 34, baseline 210
    for tone, sym, txt in (("color", CLOAK, INK), ("on-dark", MINT, WHITE), ("black", "#000000", "#000000"), ("white", WHITE, WHITE), ("steel", STEEL, STEEL)):
        d, dw = slats(FULL, 128, 128); svg(OUT/f"svg/symbol-{tone}.svg", 256, 256, p(d, sym))
        d, _ = slats(SMALL, 128, 128); svg(OUT/f"svg/symbol-small-{tone}.svg", 256, 256, p(d, sym))
        # horizontal: the D spans ascender to baseline, the gap is the width of its first slat
        k = 176/(2*R); d, dw = slats(FULL, 0, 0, k); d, _ = slats(FULL, 40 + dw/2, 122, k); gap = 60*k
        svg(OUT/f"svg/horizontal-{tone}.svg", 40 + dw + gap + WW + 40, 244, p(d, sym) + "\n  " + p([shift(t, 40 + dw + gap, 0) for t in letters], txt))
        W = WW + 80; d, _ = slats(FULL, W/2, 40 + 1.5*R, 1.5); svg(OUT/f"svg/stacked-{tone}.svg", W, 40 + 3*R + 70 + 180 + 40, p(d, sym) + "\n  " + p([shift(t, 40, 40 + 3*R + 70 - 34) for t in letters], txt))
        svg(OUT/f"svg/wordmark-{tone}.svg", WW + 80, 260, p([shift(t, 40, 8) for t in letters], txt))
    d, _ = slats(FULL, 262, 256, 1.42); svg(OUT/"svg/app-icon-square.svg", 512, 512, f'<rect width="512" height="512" fill="{CLOAK}"/>' + p(d, STEEL))
    # Android adaptive icon: 108 canvas, only the middle 72 shows, 66 is always safe
    A = OUT/"android/res"; (A/"drawable").mkdir(parents=True); (A/"mipmap-anydpi-v26").mkdir(); (A/"values").mkdir()
    d, dw = slats(FULL, 54.9, 54, 0.19); print("icon mark", round(dw, 1), "x", round(2*R*.19, 1), "corner radius", round(math.hypot(dw/2 + .9, R*.19), 1), "of 33 safe")
    vec = lambda color: ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Doomless: made by logo/build_final.py -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp"\n    android:height="108dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
        + "".join(f'    <path\n        android:fillColor="{color}"\n        android:pathData="{t}" />\n' for t in d) + "</vector>\n")
    (A/"drawable/ic_launcher_foreground.xml").write_text(vec(STEEL))
    (A/"drawable/ic_launcher_monochrome.xml").write_text(vec("#FF000000"))
    (A/"values/ic_launcher_background.xml").write_text(f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">{CLOAK}</color>\n</resources>\n')
    ad = '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@color/ic_launcher_background" />\n    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n</adaptive-icon>\n'
    for n in ("ic_launcher", "ic_launcher_round"): (A/f"mipmap-anydpi-v26/{n}.xml").write_text(ad)
    P = OUT/"png"; P.mkdir()
    for name, w in (("horizontal-color", 1600), ("horizontal-on-dark", 1600), ("stacked-color", 1200), ("stacked-on-dark", 1200), ("symbol-color", 1024), ("symbol-white", 1024), ("app-icon-square", 512)):
        subprocess.run(["rsvg-convert", "-w", str(w), str(OUT/f"svg/{name}.svg"), "-o", str(P/f"{name}.png")], check=True)
    # overview
    def use(name, x, y, w):
        s = (OUT/f"svg/{name}.svg").read_text(); vb = [float(v) for v in s.split('viewBox="')[1].split('"')[0].split()]; body = s[s.index("</title>")+8:s.rindex("</svg>")]
        return f'<g transform="translate({x} {y}) scale({w/vb[2]:.5f})">{body}</g>'
    def icon(cx, cy, r, bg, fg, spec=FULL): d, _ = slats(spec, cx + .9*r/36, cy, .19*r/36); return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="{bg}"/>' + p(d, fg)
    t = lambda x, y, s, c=INK, z=20: f'<text x="{x}" y="{y}" font-family="Helvetica, Arial" font-size="{z}" fill="{c}">{s}</text>'
    b = f'<rect width="1600" height="1000" fill="#F4F6F5"/><rect x="800" width="800" height="500" fill="{INK}"/>' + use("horizontal-color", 90, 178, 620) + use("horizontal-on-dark", 890, 178, 620)
    b += f'<rect y="500" width="800" height="500" fill="{CLOAK}"/>' + use("stacked-steel", 180, 602, 440)
    b += icon(930, 640, 90, CLOAK, STEEL) + icon(1110, 640, 60, "#2E3B35", "#CFE3D8") + icon(1230, 640, 24, CLOAK, STEEL) + icon(1300, 640, 16, CLOAK, STEEL, SMALL) + use("symbol-small-color", 1350, 624, 32) + use("symbol-small-color", 1405, 632, 16)
    b += "".join(f'<rect x="{850 + i*175}" y="800" width="155" height="90" rx="14" fill="{c}"' + (' stroke="#C9D3CE"' if c == STEEL else "") + f'/>' + t(850 + i*175, 922, n, z=18) + t(850 + i*175, 946, c, "#5F6F67", 16) for i, (n, c) in enumerate((("Cloak", CLOAK), ("Mint", MINT), ("Ink", INK), ("Steel", STEEL))))
    (OUT/"overview.svg").write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1600 1000" width="1600" height="1000">{b}</svg>')
    subprocess.run(["rsvg-convert", str(OUT/"overview.svg"), "-o", str(OUT/"overview.png")], check=True); (OUT/"overview.svg").unlink()
    def lum(c): v = [int(c[i:i+2], 16)/255 for i in (1, 3, 5)]; v = [x/12.92 if x <= .03928 else ((x+.055)/1.055)**2.4 for x in v]; return .2126*v[0]+.7152*v[1]+.0722*v[2]
    for a, c in ((STEEL, CLOAK), (MINT, INK), (CLOAK, STEEL), (INK, WHITE)): l = sorted((lum(a), lum(c))); print("contrast", a, "on", c, round((l[1]+.05)/(l[0]+.05), 1))
