#!/usr/bin/env python3
"""Suare logosu (B4, pilili perde). Tek kaynak burası: uygulama ikonu, TV afişi ve logo/*.svg buradan üretilir.
Afişteki yazı Kemer yazı tipinden yola çevrilir: fontTools gerekir (pip install fonttools)."""
import pathlib
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
NIGHT, CREAM, SUN = "#1B1221", "#F5EEE4", "#F39A3D"
FOLDS = ["#D9434A", "#B5303A", "#8E2331", "#6B1A29"]  # açıklığa en yakın kıvrımdan kenara
def circle(x, y, r): return f"M{x-r},{y}A{r},{r} 0 1,1 {x+r},{y}A{r},{r} 0 1,1 {x-r},{y}Z"
def icon_curtain():
    out = []
    for i, c in enumerate(FOLDS):
        d = 11 * i; n = lambda v: f"{v:g}"
        out.append((f"M0,0H{n(43-d)}V18A129,129 0 0,1 {n(6.4-d)},108H0Z" if 6.4-d >= 0 else f"M-60,0H{n(43-d)}V18A129,129 0 0,1 {n(6.4-d)},108H-60Z", c))
        out.append((f"M168,0H{n(65+d)}V18A129,129 0 0,0 {n(101.6+d)},108H168Z", c))
    return out
def banner_curtain():
    out = []
    for i, c in enumerate(FOLDS):
        d = 19 * i
        out += [(f"M-80,0H{72-d}A349,349 0 0,1 {22-d},180H-80Z", c), (f"M400,0H{248+d}A349,349 0 0,0 {298+d},180H400Z", c)]
    return out
def word(text, size, cx, base):
    font = TTFont(RES / "font/kemer_semibold.ttf"); gs = font.getGlyphSet(); cm = font.getBestCmap(); k = size / font["head"].unitsPerEm
    names = [cm[ord(c)] for c in text]; x = cx - sum(gs[n].width for n in names) * k / 2; d = ""
    for n in names:
        p = SVGPathPen(gs, ntos=lambda v: f"{v:.2f}".rstrip("0").rstrip(".")); gs[n].draw(TransformPen(p, (k, 0, 0, -k, x, base))); d += p.getCommands(); x += gs[n].width * k
    return d
HEAD = "<!-- logo/uret.py üretir; elle değiştirme. -->\n"
def vector(w, h, parts):
    return HEAD + f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{w}dp" android:height="{h}dp" android:viewportWidth="{w}" android:viewportHeight="{h}">\n' + "".join(f'    <path android:fillColor="{c}" android:pathData="{d}" />\n' for d, c in parts) + "</vector>\n"
def svg(w, h, parts): return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}">' + "".join(f'<path d="{d}" fill="{c}"/>' for d, c in parts) + "</svg>\n"
if __name__ == "__main__":
    back = [("M0,0H108V108H0Z", NIGHT)] + icon_curtain(); sun = [(circle(54, 88, 20), SUN)]
    banner = [("M0,0H320V180H0Z", NIGHT)] + banner_curtain() + [(circle(160, 180, 42), SUN), (word("Suare", 54, 160, 95), CREAM)]
    (RES / "drawable/mark_bg.xml").write_text(vector(108, 108, back)); (RES / "drawable/mark.xml").write_text(vector(108, 108, sun))
    (RES / "drawable/banner.xml").write_text(vector(320, 180, banner))
    (ROOT / "logo/suare-ikon.svg").write_text(svg(108, 108, back + sun)); (ROOT / "logo/suare-afis.svg").write_text(svg(320, 180, banner))
