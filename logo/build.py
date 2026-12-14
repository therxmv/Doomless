"""Draws the Doomless concepts as plain filled SVG paths: python3 logo/build.py"""
import math, pathlib
OUT = pathlib.Path(__file__).parent / "concepts"
f = lambda v: f"{round(v, 2):g}"
def ring_o(cx, cy, R, r): return circ(cx, cy, R) + circ(cx, cy, r)
def circ(cx, cy, r): return f"M{f(cx-r)} {f(cy)}A{f(r)} {f(r)} 0 1 1 {f(cx+r)} {f(cy)}A{f(r)} {f(r)} 0 1 1 {f(cx-r)} {f(cy)}Z"
def rect(x, y, w, h): return f"M{f(x)} {f(y)}H{f(x+w)}V{f(y+h)}H{f(x)}Z"

class Word:
    """Lowercase geometric letters: x-height 120, round letters overshoot by 2, stems W, horizontals H."""
    W, H, TOP, BASE, ASC = 30, 27, 90, 210, 34
    def __init__(s, x=0): s.x, s.d = x, []
    def gap(s, g): s.x += g; return s
    @property
    def cy(s): return (s.TOP + s.BASE) / 2
    R = 62
    def o(s, lid=None):
        cx = s.x + s.R; r = s.R - s.W + 1
        s.d.append(eye_o(cx, s.cy, lid=lid) if lid is not None else ring_o(cx, s.cy, s.R, r)); s.x += 2*s.R; return s
    def dd(s):
        # bowl and stem as one outline: the stem's right edge is tangent to the bowl
        R, r, cy = s.R, s.R - s.W + 1, s.cy; cx = s.x + R; right = cx + R; left = right - s.W
        dy = math.sqrt(R*R - (left-cx)**2)
        s.d.append(f"M{f(right)} {s.ASC}H{f(left)}V{f(cy-dy)}A{R} {R} 0 1 0 {f(cx+math.sqrt(R*R-(s.BASE-cy)**2))} {s.BASE}H{f(right)}Z" + circ(cx, cy, r)); s.x += 2*R; return s
    def m(s):
        W, T, B = s.W, s.TOP, s.BASE; c = 35; R = (c + 2*W)/2; r = c/2; H = s.H - 1
        x0 = s.x; x1 = x0 + W; x2 = x1 + c; x3 = x2 + W; x4 = x3 + c; x5 = x4 + W
        top = T - 2; yo = top + R; yi = top + H + r; mid = (x2+x3)/2; c1 = x0 + R
        # two equal arches; the first grows out of the stem's square corner
        s.d.append(f"M{f(x0)} {B}V{T}H{f(c1-math.sqrt(R*R-(R-2)**2))}A{f(R)} {f(R)} 0 0 1 {f(mid)} {f(yo-math.sqrt(R*R-(mid-c1)**2))}A{f(R)} {f(R)} 0 0 1 {f(x5)} {f(yo)}V{B}H{f(x4)}"
                   f"V{f(yi)}A{f(r)} {f(r)} 0 0 0 {f(x3)} {f(yi)}V{B}H{f(x2)}V{f(yi)}A{f(r)} {f(r)} 0 0 0 {f(x1)} {f(yi)}V{B}Z")
        s.x = x5; return s
    def l(s): s.d.append(rect(s.x, s.ASC, s.W, s.BASE - s.ASC)); s.x += s.W; return s
    def e(s):
        R, r, cy = s.R, s.R - s.W + 1, s.cy; cx = s.x + R; b1, b2 = -9, 15; a = math.radians(42)
        P = lambda q, y: math.sqrt(q*q - y*y)
        s.d.append(f"M{f(cx+P(R,b2))} {f(cy+b2)}A{R} {R} 0 1 0 {f(cx+R*math.cos(a))} {f(cy+R*math.sin(a))}L{f(cx+r*math.cos(a))} {f(cy+r*math.sin(a))}"
                   f"A{r} {r} 0 0 1 {f(cx-P(r,b2))} {f(cy+b2)}ZM{f(cx-P(r,b1))} {f(cy+b1)}A{r} {r} 0 0 1 {f(cx+P(r,b1))} {f(cy+b1)}Z"); s.x += 2*R; return s
    def ss(s):
        T, B, H = s.TOP-2, s.BASE+2, s.H; g = (B-T-3*H)/2; Ro, ri = g/2+H, g/2; w = 18; xl = s.x+Ro; xr = xl+w; y = [T, T+H, T+H+g, T+2*H+g, B-H, B]
        e, st = xr + Ro - 9, s.x + 3
        s.d.append(f"M{f(e)} {f(y[0])}H{f(xl)}A{f(Ro)} {f(Ro)} 0 0 0 {f(xl)} {f(y[3])}H{f(xr)}A{f(ri)} {f(ri)} 0 0 1 {f(xr)} {f(y[4])}H{f(st)}V{f(y[5])}H{f(xr)}"
                   f"A{f(Ro)} {f(Ro)} 0 0 0 {f(xr)} {f(y[2])}H{f(xl)}A{f(ri)} {f(ri)} 0 0 1 {f(xl)} {f(y[1])}H{f(e)}Z"); s.x = xr + Ro; return s

def word(x=0, lid=None):
    w = Word(x); w.dd().gap(12).o(lid).gap(6 if lid is not None else 7).o(lid).gap(13).m().gap(16).l().gap(12).e().gap(10).ss().gap(9).ss(); return w
def save(name, title, width, paths, height=256):
    body = "\n  ".join(f'<path fill="{c}" fill-rule="evenodd" d="{d}"/>' for c, d in paths)
    (OUT / name).write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {f(width)} {height}" width="{f(width)}" height="{height}" role="img" aria-labelledby="t">\n  <title id="t">{title}</title>\n  {body}\n</svg>\n')

K = "#111"
# A: a solid D with a minus cut out = a no-entry sign. Optical centre of the bar sits left of the bowl's edge.
def noentry(ox=0, oy=0, k=1.0):
    X = lambda v: f(ox + v*k); Y = lambda v: f(oy + v*k); S = lambda v: f(v*k)
    return (f"M{X(54)} {Y(22)}H{X(126)}A{S(106)} {S(106)} 0 0 1 {X(126)} {Y(234)}H{X(54)}A{S(18)} {S(18)} 0 0 1 {X(36)} {Y(216)}V{Y(40)}A{S(18)} {S(18)} 0 0 1 {X(54)} {Y(22)}Z"
            f"M{X(80)} {Y(105)}A{S(6)} {S(6)} 0 0 0 {X(74)} {Y(111)}V{Y(145)}A{S(6)} {S(6)} 0 0 0 {X(80)} {Y(151)}H{X(184)}A{S(6)} {S(6)} 0 0 0 {X(190)} {Y(145)}V{Y(111)}A{S(6)} {S(6)} 0 0 0 {X(184)} {Y(105)}Z")
# B: a round head in a sleep mask
def arc_band(cx, cy, r, w, a0, a1):
    """Round-ended arc stroke as an outline, angles in degrees, clockwise on screen."""
    p = lambda q, a: (cx + q*math.cos(math.radians(a)), cy + q*math.sin(math.radians(a))); o, i, e = r + w/2, r - w/2, w/2
    (x1, y1), (x2, y2), (x3, y3), (x4, y4) = p(o, a0), p(o, a1), p(i, a1), p(i, a0); big = int(a1 - a0 > 180)
    return f"M{f(x1)} {f(y1)}A{f(o)} {f(o)} 0 {big} 1 {f(x2)} {f(y2)}A{f(e)} {f(e)} 0 0 1 {f(x3)} {f(y3)}A{f(i)} {f(i)} 0 {big} 0 {f(x4)} {f(y4)}A{f(e)} {f(e)} 0 0 1 {f(x1)} {f(y1)}Z"
def mask():
    # head with the mask cut out as a real hole; the strap runs off both sides
    cy, r, c1, c2, h = 114, 47, 80, 176, 8
    dx = math.sqrt(r*r - h*h); mx = (c2 - c1)/2; hx = r - 18; n = math.sqrt(r*r - hx*hx)
    R = 112; ex = math.sqrt(R*R - (cy - h - 128)**2); ex2 = math.sqrt(R*R - (cy + h - 128)**2)
    top = f"M{f(128-ex)} {f(cy-h)}A{R} {R} 0 0 1 {f(128+ex)} {f(cy-h)}H{f(c2+dx)}A{r} {r} 0 0 0 {f(c2-n)} {f(cy-hx)}H{f(c1+n)}A{r} {r} 0 0 0 {f(c1-dx)} {f(cy-h)}Z"
    bot = f"M{f(128-ex2)} {f(cy+h)}A{R} {R} 0 0 0 {f(128+ex2)} {f(cy+h)}H{f(c2+dx)}A{r} {r} 0 0 1 {f(c2-n)} {f(cy+hx)}H{f(c1+n)}A{r} {r} 0 0 1 {f(c1-dx)} {f(cy+h)}Z"
    lids = arc_band(c1, cy - 6, 22, 14, 15, 165) + arc_band(c2, cy - 6, 22, 14, 15, 165)
    return top + bot + lids + arc_band(128, 178, 22, 13, 30, 150)
def eye_o(cx, cy, R=62, r=42, lid=-4, p=20):
    """Half-lidded eye that is still an o: the pupil hangs from the lid."""
    x = math.sqrt(r*r - lid*lid); y = cy + lid
    return circ(cx, cy, R) + f"M{f(cx-x)} {f(y)}H{f(cx-p)}A{p} {p} 0 0 0 {f(cx+p)} {f(y)}H{f(cx+x)}A{r} {r} 0 0 1 {f(cx-x)} {f(y)}Z"

save("a-symbol.svg", "Doomless: no-entry D", 256, [(K, noentry())])
w = word(300); save("a-lockup.svg", "Doomless", w.x + 12, [(K, noentry())] + [(K, d) for d in w.d])
save("b-symbol.svg", "Doomless: sleep mask", 256, [(K, mask())])
w = word(290); save("b-lockup.svg", "Doomless", w.x + 12, [(K, mask())] + [(K, d) for d in w.d])
save("c-symbol.svg", "Doomless: unbothered eyes", 256, [(K, eye_o(66, 128, 60, 42, -4, 20)), (K, eye_o(190, 128, 60, 42, -4, 20))])
w = word(12, lid=-4); save("c-lockup.svg", "Doomless", w.x + 12, [(K, d) for d in w.d])

# How each symbol looks as an Android icon: colour, themed, and true 48 px
Y, INK = "#FFC93C", "#17131F"
def icon(x, y, r, d, bg, fg, k): 
    q = 2*r*k/256
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{bg}"/><path transform="translate({f(x-128*q)} {f(y-128*q)}) scale({f(q) if q > 1 else round(q, 4)})" fill="{fg}" fill-rule="evenodd" d="{d}"/>'
c_sym = eye_o(66, 128, 60, 42, -4, 20) + eye_o(190, 128, 60, 42, -4, 20)
a_ctr = noentry(ox=6)
rows = []
for n, (d, k) in enumerate([(a_ctr, .6), (mask(), .7), (c_sym, .74)]):
    x = 60 + n*500
    rows.append(f'<text x="{x}" y="52" font-family="Helvetica, Arial" font-weight="700" font-size="30" fill="#fff">{"ABC"[n]}</text>' + icon(x+110, 190, 110, d, Y, INK, k) + icon(x+290, 136, 56, d, "#3A3550", "#D9CFFF", k) + icon(x+290, 246, 24, d, Y, INK, k) + icon(x+350, 246, 16, d, Y, INK, k))
(OUT / "icons.svg").write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1520 340" width="1520" height="340"><rect width="1520" height="340" fill="#100D18"/>{"".join(rows)}</svg>')
