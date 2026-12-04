"""Builds the Butiki logo set as outlined SVGs (no font dependency)."""
import os, sys
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.boundsPen import BoundsPen

FONT, OUT = sys.argv[1], sys.argv[2]
os.makedirs(OUT, exist_ok=True)

INDIGO, SAFRAN, INK, WHITE = "#3A2FA8", "#E8A10C", "#1D1D1F", "#FFFFFF"
INDIGO_DARK = "#B3A8FF"

f = instantiateVariableFont(TTFont(FONT), {"wght": 700, "opsz": 48, "wdth": 100})
gs, cmap, hmtx = f.getGlyphSet(), f.getBestCmap(), f["hmtx"]

def bounds(ch):
    bp = BoundsPen(gs); gs[cmap[ord(ch)]].draw(bp); return bp.bounds

XH = bounds("x")[3]          # x-height (font units, y up)
ASC = bounds("b")[3]         # ascender height
TRACK = -0.03 * 1000

def glyph_paths(text, x0, base):
    """Returns (body_paths, idot_paths), y flipped to SVG space, baseline at `base`."""
    body, dots, x = [], [], x0
    for ch in text:
        g = cmap[ord(ch)]
        if ch == "i":
            # split the i into stem and dot by contour: the dot is the contour above x-height
            from fontTools.pens.recordingPen import DecomposingRecordingPen
            rp = DecomposingRecordingPen(gs); gs[g].draw(rp)
            contours, cur = [], []
            for op, args in rp.value:
                cur.append((op, args))
                if op in ("closePath", "endPath"):
                    contours.append(cur); cur = []
            for c in contours:
                sp = SVGPathPen(gs); tp = TransformPen(sp, (1, 0, 0, -1, x, base))
                ys = [pt[1] for op, args in c for pt in args]
                for op, args in c: getattr(tp, op)(*args)
                (dots if min(ys) > XH * 0.9 else body).append(sp.getCommands())
        else:
            sp = SVGPathPen(gs); gs[g].draw(TransformPen(sp, (1, 0, 0, -1, x, base)))
            body.append(sp.getCommands())
        x += hmtx[g][0] + TRACK
    return body, dots, x - TRACK

def symbol(x0, base, body_fill, band_fill, mono=False):
    """Paper shopping bag: folded band on top (safran), body taller than wide, thin handle up to the ascender."""
    W, sw = 0.94 * XH, 0.095 * XH
    top = base - XH
    band_h, gap = 0.21 * XH, 0.045 * XH
    rt, rb = 0.05 * XH, 0.17 * XH
    hx1, hx2 = x0 + 0.3 * W, x0 + 0.7 * W
    r = (hx2 - hx1) / 2
    arc_c = base - ASC + sw / 2 + r
    handle = (f'<path d="M{hx1:.1f} {top + 1:.1f}V{arc_c:.1f}A{r:.1f} {r:.1f} 0 0 1 {hx2:.1f} {arc_c:.1f}V{top + 1:.1f}" '
              f'fill="none" stroke="{body_fill}" stroke-width="{sw:.1f}"/>')
    bt, bb = top, top + band_h
    band = (f'<path d="M{x0 + rt:.1f} {bt:.1f}H{x0 + W - rt:.1f}A{rt:.1f} {rt:.1f} 0 0 1 {x0 + W:.1f} {bt + rt:.1f}'
            f'V{bb:.1f}H{x0:.1f}V{bt + rt:.1f}A{rt:.1f} {rt:.1f} 0 0 1 {x0 + rt:.1f} {bt:.1f}Z" fill="{body_fill if mono else band_fill}"/>')
    yt = bb + gap
    body = (f'<path d="M{x0:.1f} {yt:.1f}H{x0 + W:.1f}V{base - rb:.1f}A{rb:.1f} {rb:.1f} 0 0 1 {x0 + W - rb:.1f} {base:.1f}'
            f'H{x0 + rb:.1f}A{rb:.1f} {rb:.1f} 0 0 1 {x0:.1f} {base - rb:.1f}Z" fill="{body_fill}"/>')
    return handle + band + body, W

def svg(w, h, inner, title, bg=None):
    rect = f'<rect width="100%" height="100%" fill="{bg}"/>' if bg else ""
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w:.0f} {h:.0f}" role="img" aria-labelledby="t">'
            f'<title id="t">{title}</title>{rect}{inner}</svg>\n')

def write(name, s):
    open(os.path.join(OUT, name), "w").write(s)

PAD = 0.5 * XH  # clear space = half the x-height on every side (rule documented in BRAND.md)

def horizontal(name, sym_c, dot_c, word_c, idot_c, bg=None, mono=False):
    base = PAD + ASC
    sym, W = symbol(PAD, base, sym_c, dot_c, mono)
    body, dots, end = glyph_paths("butiki", PAD + W + 0.36 * XH, base)
    word = "".join(f'<path d="{d}" fill="{word_c}"/>' for d in body)
    word += "".join(f'<path d="{d}" fill="{idot_c}"/>' for d in dots)
    write(name, svg(end + PAD, base + PAD, sym + word, "Butiki", bg))

def vertical(name, sym_c, dot_c, word_c, idot_c, bg=None):
    wb, wd, wend = glyph_paths("butiki", 0, 0)
    ww = wend
    S = 1.9  # symbol scaled up above the wordmark
    W = 0.94 * XH * S
    total_w = max(ww, W) + 2 * PAD
    sym_h = ASC * S
    sym, _ = symbol(0, 0, sym_c, dot_c)
    sym_g = f'<g transform="translate({(total_w - W)/2:.1f} {PAD + sym_h:.1f}) scale({S})">{sym}</g>'
    wy = PAD + sym_h + 0.55 * XH + ASC
    wx = (total_w - ww) / 2
    wb, wd, _ = glyph_paths("butiki", wx, wy)
    word = "".join(f'<path d="{d}" fill="{word_c}"/>' for d in wb) + "".join(f'<path d="{d}" fill="{idot_c}"/>' for d in wd)
    write(name, svg(total_w, wy + PAD, sym_g + word, "Butiki", bg))

def mark(name, size, bg, sym_c, dot_c, radius_ratio=0.2237, fill_ratio=0.62, mono=False, square=False):
    """Symbol centred in a square (app icon / favicon). radius 0 => transparent tile."""
    W = 0.94 * XH
    s = size * fill_ratio / max(W, ASC)
    sym, _ = symbol(0, 0, sym_c, dot_c, mono)
    tx = (size - W * s) / 2
    ty = (size - ASC * s) / 2 + ASC * s
    tile = ""
    if bg:
        rr = 0 if square else size * radius_ratio
        tile = f'<rect width="{size}" height="{size}" rx="{rr:.1f}" fill="{bg}"/>'
    write(name, f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {size} {size}">{tile}'
                f'<g transform="translate({tx:.2f} {ty:.2f}) scale({s:.4f})">{sym}</g></svg>\n')

# Logos
horizontal("butiki-logo.svg", INDIGO, SAFRAN, INK, SAFRAN)
horizontal("butiki-logo-negatif.svg", WHITE, SAFRAN, WHITE, SAFRAN, bg=INDIGO)
horizontal("butiki-logo-sombre.svg", INDIGO_DARK, SAFRAN, WHITE, SAFRAN, bg=INK)
horizontal("butiki-logo-noir.svg", INK, INK, INK, INK, mono=True)
horizontal("butiki-logo-blanc.svg", WHITE, WHITE, WHITE, WHITE, mono=True)
vertical("butiki-logo-vertical.svg", INDIGO, SAFRAN, INK, SAFRAN)
# Symbol
mark("butiki-symbole.svg", 512, None, INDIGO, SAFRAN, fill_ratio=0.9)
mark("butiki-symbole-noir.svg", 512, None, INK, INK, fill_ratio=0.9, mono=True)
# App icons (square masters; iOS/Android apply their own mask)
mark("app-icon.svg", 1024, INDIGO, WHITE, SAFRAN, square=True, fill_ratio=0.56)
mark("app-icon-arrondi.svg", 1024, INDIGO, WHITE, SAFRAN, fill_ratio=0.56)
mark("app-icon-sombre.svg", 1024, INK, INDIGO_DARK, SAFRAN, fill_ratio=0.56)
mark("icon-maskable.svg", 512, INDIGO, WHITE, SAFRAN, square=True, fill_ratio=0.46)  # PWA safe zone (80 %)
mark("favicon.svg", 64, INDIGO, WHITE, SAFRAN, radius_ratio=0.22, fill_ratio=0.7)
print("XH", XH, "ASC", ASC)
