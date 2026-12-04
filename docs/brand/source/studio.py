"""Visuels d'exemple façon photo de studio (SVG détaillés, rendus ensuite en WebP par Chrome).
Ce ne sont pas de vraies photos : la vraie boutique utilise les photos du commerçant."""
import math, os, sys

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
W = 1200

# ----------------------------------------------------------------- briques communes

def defs_common(bg_top, bg_bottom, floor):
    return f'''
<radialGradient id="bgLight" cx=".32" cy=".22" r=".95"><stop offset="0" stop-color="{bg_top}"/><stop offset="1" stop-color="{bg_bottom}"/></radialGradient>
<linearGradient id="floor" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{floor}" stop-opacity=".0"/><stop offset=".35" stop-color="{floor}" stop-opacity=".55"/><stop offset="1" stop-color="{floor}" stop-opacity=".9"/></linearGradient>
<filter id="blur30" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="30"/></filter>
<filter id="blur12" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="12"/></filter>
<filter id="blur4" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="4"/></filter>
<filter id="grain" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".9" numOctaves="2" seed="3"/><feColorMatrix values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 .055 0"/><feComposite in2="SourceGraphic" operator="in"/></filter>
<filter id="weave" x="0" y="0" width="100%" height="100%"><feTurbulence type="turbulence" baseFrequency=".9 .06" numOctaves="1" seed="8"/><feColorMatrix values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 .22 0"/><feComposite in2="SourceGraphic" operator="in"/></filter>
<linearGradient id="shadeLR" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#fff" stop-opacity=".22"/><stop offset=".45" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".38"/></linearGradient>
<linearGradient id="shadeTB" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".18"/><stop offset=".5" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".28"/></linearGradient>
<radialGradient id="spec" cx=".35" cy=".3" r=".5"><stop offset="0" stop-color="#fff" stop-opacity=".85"/><stop offset=".35" stop-color="#fff" stop-opacity=".15"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>
'''

def scene(body, defs="", bg=("#f6f2ec", "#e4ddd2", "#d8cfc2"), w=W, h=W, horizon=.72, grain=True, zoom=1.0):
    top, bottom, floor = bg
    if zoom != 1.0:
        body = f'<g transform="translate(600 640) scale({zoom}) translate(-600 -640)">{body}</g>'
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}">
<defs>{defs_common(top, bottom, floor)}{defs}</defs>
<rect width="{w}" height="{h}" fill="url(#bgLight)"/>
<rect y="{h*horizon - h*.18}" width="{w}" height="{h - h*horizon + h*.18}" fill="url(#floor)"/>
{body}
{f'<rect width="{w}" height="{h}" fill="#888" filter="url(#grain)"/>' if grain else ''}
</svg>'''

def shadow(cx, cy, rx, ry=None, op=.35):
    ry = ry or rx * .14
    return (f'<ellipse cx="{cx}" cy="{cy}" rx="{rx}" ry="{ry}" fill="#2b2117" opacity="{op}" filter="url(#blur30)"/>'
            f'<ellipse cx="{cx}" cy="{cy - ry*.15}" rx="{rx*.72}" ry="{ry*.45}" fill="#1a130c" opacity="{op*.9}" filter="url(#blur12)"/>')

def wax(pid, a, b, c, size=64, rot=0):
    """Motif de pagne wax : cercles concentriques, losanges, feuilles."""
    s = size
    return f'''<pattern id="{pid}" width="{s}" height="{s}" patternUnits="userSpaceOnUse" patternTransform="rotate({rot})">
<rect width="{s}" height="{s}" fill="{a}"/>
<circle cx="{s*.25}" cy="{s*.25}" r="{s*.19}" fill="{b}"/><circle cx="{s*.25}" cy="{s*.25}" r="{s*.12}" fill="{a}"/><circle cx="{s*.25}" cy="{s*.25}" r="{s*.06}" fill="{c}"/>
<circle cx="{s*.75}" cy="{s*.75}" r="{s*.19}" fill="{b}"/><circle cx="{s*.75}" cy="{s*.75}" r="{s*.12}" fill="{a}"/><circle cx="{s*.75}" cy="{s*.75}" r="{s*.06}" fill="{c}"/>
<path d="M{s*.75} {s*.04} L{s*.92} {s*.25} L{s*.75} {s*.46} L{s*.58} {s*.25}Z" fill="{c}"/>
<path d="M{s*.25} {s*.54} L{s*.42} {s*.75} L{s*.25} {s*.96} L{s*.08} {s*.75}Z" fill="{c}"/>
<path d="M0 {s*.5} Q{s*.25} {s*.42} {s*.5} {s*.5} T{s} {s*.5}" stroke="{b}" stroke-width="{s*.03}" fill="none" opacity=".7"/>
</pattern>'''

def bogolan(pid, ground="#3b2a1e", ink="#efe2c8", size=90):
    s = size
    return f'''<pattern id="{pid}" width="{s}" height="{s}" patternUnits="userSpaceOnUse">
<rect width="{s}" height="{s}" fill="{ground}"/>
<path d="M0 {s*.18} H{s} M0 {s*.82} H{s}" stroke="{ink}" stroke-width="{s*.05}"/>
<path d="M{s*.12} {s*.32} L{s*.32} {s*.5} L{s*.12} {s*.68} M{s*.52} {s*.32} L{s*.72} {s*.5} L{s*.52} {s*.68}" stroke="{ink}" stroke-width="{s*.045}" fill="none"/>
<circle cx="{s*.88}" cy="{s*.5}" r="{s*.05}" fill="{ink}"/>
</pattern>'''

def shaded(path, fill, clip_id, extra_overlay=""):
    """Forme pleine + texture de tissage + lumière (gauche claire, droite sombre) via un clip."""
    return f'''<clipPath id="{clip_id}"><path d="{path}"/></clipPath>
<g clip-path="url(#{clip_id})"><path d="{path}" fill="{fill}"/><rect width="{W*2}" height="{W*2}" x="-{W/2}" y="-{W/2}" fill="#777" filter="url(#weave)" opacity=".7"/>
<rect x="0" y="0" width="{W}" height="{W}" fill="url(#shadeLR)"/><rect x="0" y="0" width="{W}" height="{W}" fill="url(#shadeTB)"/>{extra_overlay}</g>'''

# ----------------------------------------------------------------- produits

def tote(cx=600, base=880, s=1.0, pat="url(#wx1)", leather="#7b4a24", cid="tote"):
    w, h = 520 * s, 500 * s
    l, t = cx - w / 2, base - h
    body = f"M{l} {t+12*s} Q{cx} {t-10*s} {l+w} {t+12*s} L{l+w-26*s} {base} Q{cx} {base+14*s} {l+26*s} {base} Z"
    handle = lambda x0, x1: f'<path d="M{x0} {t+30*s} C{x0} {t-230*s} {x1} {t-230*s} {x1} {t+30*s}" fill="none" stroke="{leather}" stroke-width="{24*s}" stroke-linecap="round"/><path d="M{x0} {t+30*s} C{x0} {t-230*s} {x1} {t-230*s} {x1} {t+30*s}" fill="none" stroke="#fff" stroke-opacity=".18" stroke-width="{5*s}" transform="translate({-5*s} {-4*s})"/>'
    trim = f"M{l} {t+12*s} Q{cx} {t-10*s} {l+w} {t+12*s} L{l+w-3*s} {t+64*s} Q{cx} {t+44*s} {l+3*s} {t+64*s} Z"
    return (shadow(cx, base + 6, w * .55, 34 * s) + handle(l + w * .27, l + w * .73) +
            shaded(body, pat, cid) +
            f'<g clip-path="url(#{cid})"><path d="{trim}" fill="{leather}"/><path d="{trim}" fill="url(#shadeLR)"/></g>' +
            f'<path d="M{l+6*s} {t+70*s} Q{cx} {t+50*s} {l+w-6*s} {t+70*s}" stroke="#f3e6cf" stroke-width="{2.5*s}" stroke-dasharray="{10*s} {8*s}" fill="none" opacity=".75"/>' +
            "".join(f'<circle cx="{x}" cy="{t+36*s}" r="{9*s}" fill="#d9b15a"/><circle cx="{x-2*s}" cy="{t+33*s}" r="{4*s}" fill="#fff6d8" opacity=".8"/>' for x in (l + w * .27, l + w * .73)))

def dress(cx=600, pat="url(#wx2)", cid="dress"):
    # cintre
    hook = f'<path d="M{cx} 150 q0 -40 28 -40 q26 0 26 24 q0 18 -24 30 L{cx} 190" stroke="#8a8f98" stroke-width="9" fill="none" stroke-linecap="round"/><path d="M{cx-190} 268 L{cx} 190 L{cx+190} 268" stroke="#6b4a2e" stroke-width="16" fill="none" stroke-linecap="round"/>'
    body = (f"M{cx-95} 205 Q{cx} 250 {cx+95} 205 L{cx+185} 290 L{cx+130} 340 L{cx+120} 380 "
            f"Q{cx+210} 700 {cx+250} 1010 Q{cx} 1060 {cx-250} 1010 Q{cx-210} 700 {cx-120} 380 L{cx-130} 340 L{cx-185} 290 Z")
    folds = "".join(f'<path d="M{cx+x} 420 Q{cx+x*1.4} 720 {cx+x*1.9} 1030" stroke="#000" stroke-opacity=".13" stroke-width="18" fill="none" filter="url(#blur4)"/>' for x in (-90, -20, 55, 120))
    belt = f'<path d="M{cx-122} 400 Q{cx} 425 {cx+122} 400 L{cx+124} 438 Q{cx} 462 {cx-124} 438Z" fill="#2c1d12"/>'
    return shadow(cx, 1070, 300, 30, .25) + hook + shaded(body, pat, cid, folds + belt)

def shirt(cx=600, pat="url(#wx5)", cid="shirt"):
    body = (f"M{cx-110} 230 L{cx-40} 205 Q{cx} 240 {cx+40} 205 L{cx+110} 230 L{cx+330} 370 L{cx+270} 500 L{cx+175} 450 "
            f"L{cx+175} 960 Q{cx} 985 {cx-175} 960 L{cx-175} 450 L{cx-270} 500 L{cx-330} 370 Z")
    collar = f'<path d="M{cx-40} 205 L{cx} 300 L{cx+40} 205" fill="none" stroke="#000" stroke-opacity=".25" stroke-width="10"/>'
    placket = f'<path d="M{cx} 300 V965" stroke="#000" stroke-opacity=".18" stroke-width="5"/>' + "".join(
        f'<circle cx="{cx}" cy="{360+i*120}" r="9" fill="#f6efe3"/><circle cx="{cx-2}" cy="{358+i*120}" r="3.5" fill="#fff"/>' for i in range(5))
    folds = "".join(f'<path d="M{cx+x} 520 Q{cx+x*1.1} 760 {cx+x*1.25} 960" stroke="#000" stroke-opacity=".12" stroke-width="14" fill="none" filter="url(#blur4)"/>' for x in (-110, 90))
    return shadow(cx, 990, 300, 30, .28) + shaded(body, pat, cid, collar + placket + folds)

def bead(x, y, r, color):
    return (f'<circle cx="{x}" cy="{y}" r="{r}" fill="{color}"/>'
            f'<circle cx="{x}" cy="{y}" r="{r}" fill="url(#beadShade)"/>'
            f'<ellipse cx="{x - r*.35}" cy="{y - r*.38}" rx="{r*.32}" ry="{r*.22}" fill="#fff" opacity=".75"/>')

BEAD_DEFS = '<radialGradient id="beadShade" cx=".38" cy=".32" r=".75"><stop offset="0" stop-color="#fff" stop-opacity=".25"/><stop offset=".55" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".45"/></radialGradient>'
PALETTE = ["#e9a21a", "#8b1e3f", "#0e7a6d", "#1f3c5a", "#f1e3c6", "#c2471d"]

def bracelet(cx=600, cy=720, rx=270, ry=120, n=26):
    pts = [(cx + rx * math.cos(2 * math.pi * i / n), cy + ry * math.sin(2 * math.pi * i / n)) for i in range(n)]
    back = [p for p in pts if p[1] < cy]
    front = [p for p in pts if p[1] >= cy]
    out = shadow(cx, cy + ry + 24, rx * 1.05, 40, .3)
    out += "".join(bead(x, y, 30, PALETTE[i % 6]) for i, (x, y) in enumerate(back))
    out += "".join(bead(x, y, 34, PALETTE[(i + 3) % 6]) for i, (x, y) in enumerate(sorted(front, key=lambda p: p[1])))
    return out

def necklace(cx=600, top=260, rx=330, ry=470, n=34):
    out = shadow(cx, top + ry + 60, rx * .9, 30, .18)
    out += f'<path d="M{cx-rx} {top} Q{cx} {top + ry*2.05} {cx+rx} {top}" stroke="#b8862f" stroke-width="4" fill="none"/>'
    for i in range(n):
        t = 0.06 + 0.88 * i / (n - 1)
        x = (1 - t) ** 2 * (cx - rx) + 2 * (1 - t) * t * cx + t ** 2 * (cx + rx)
        y = (1 - t) ** 2 * top + 2 * (1 - t) * t * (top + ry * 2.05) + t ** 2 * top
        big = i % 5 == 2
        out += bead(x, y, 36 if big else 22, PALETTE[i % 6])
    return out

def jar(cx=600, base=960, w=360, h=420, lid="#7b4a24", body="#f3e2b8", label="Karité", sub="Pur, non raffiné", label_bg="#fffaf0", ink="#5a3a1e", cid="jar", glass=False):
    l, t = cx - w / 2, base - h
    path = f"M{l} {t+40} Q{l} {t} {l+40} {t} H{l+w-40} Q{l+w} {t} {l+w} {t+40} V{base-30} Q{l+w} {base} {l+w-40} {base} H{l+40} Q{l} {base} {l} {base-30} Z"
    out = shadow(cx, base + 4, w * .68, 30)
    out += shaded(path, body, cid, f'<rect x="{l}" y="{t}" width="{w}" height="{h}" fill="url(#spec)" opacity="{.9 if glass else .45}"/>')
    out += f'<rect x="{l-14}" y="{t-80}" width="{w+28}" height="96" rx="18" fill="{lid}"/><rect x="{l-14}" y="{t-80}" width="{w+28}" height="96" rx="18" fill="url(#shadeLR)"/>'
    out += "".join(f'<path d="M{l-14} {t-80+y} H{l+w+14}" stroke="#000" stroke-opacity=".12" stroke-width="3"/>' for y in (22, 44, 66))
    lw, lh = w * .72, h * .42
    out += f'<rect x="{cx-lw/2}" y="{t+h*.3}" width="{lw}" height="{lh}" rx="10" fill="{label_bg}"/>'
    out += f'<text x="{cx}" y="{t+h*.3+lh*.48}" font-family="Georgia, serif" font-size="{w*.15}" fill="{ink}" text-anchor="middle">{label}</text>'
    out += f'<text x="{cx}" y="{t+h*.3+lh*.75}" font-family="Helvetica, Arial, sans-serif" font-size="{w*.055}" letter-spacing="3" fill="{ink}" opacity=".7" text-anchor="middle">{sub.upper()}</text>'
    return out

def bottle(cx=600, base=990, color="#f7f3e6", liquid="#f3e7c0", label="Coco", ink="#2f4f1f", cap="#3f6b2a"):
    w, h = 250, 560
    l, t = cx - w / 2, base - h
    path = f"M{l} {t+150} Q{l} {t+90} {cx-50} {t+60} V{t} H{cx+50} V{t+60} Q{l+w} {t+90} {l+w} {t+150} V{base-26} Q{l+w} {base} {l+w-26} {base} H{l+26} Q{l} {base} {l} {base-26} Z"
    out = shadow(cx, base + 4, w * .8, 28)
    out += shaded(path, liquid, "bottle", f'<rect x="{l}" y="{t+180}" width="{w}" height="{h}" fill="{color}" opacity=".35"/><rect x="{l+20}" y="{t+120}" width="30" height="{h-170}" rx="15" fill="#fff" opacity=".45"/>')
    out += f'<rect x="{cx-58}" y="{t-70}" width="116" height="90" rx="14" fill="{cap}"/><rect x="{cx-58}" y="{t-70}" width="116" height="90" rx="14" fill="url(#shadeLR)"/>'
    out += f'<rect x="{l+18}" y="{t+260}" width="{w-36}" height="190" rx="8" fill="#fffdf6"/>'
    out += f'<text x="{cx}" y="{t+355}" font-family="Georgia, serif" font-size="58" fill="{ink}" text-anchor="middle">{label}</text>'
    out += f'<text x="{cx}" y="{t+405}" font-family="Helvetica, Arial, sans-serif" font-size="17" letter-spacing="3" fill="{ink}" opacity=".7" text-anchor="middle">HUILE VIERGE</text>'
    return out

def soap(cx=600, cy=760):
    top = f"M{cx-250} {cy-40} Q{cx-250} {cy-110} {cx-170} {cy-120} H{cx+170} Q{cx+250} {cy-110} {cx+250} {cy-40} L{cx+240} {cy+60} Q{cx+230} {cy+120} {cx+160} {cy+120} H{cx-160} Q{cx-230} {cy+120} {cx-240} {cy+60} Z"
    out = shadow(cx, cy + 128, 300, 34)
    out += shaded(top, "#3a2c22", "soap", f'<ellipse cx="{cx-60}" cy="{cy-60}" rx="190" ry="40" fill="#fff" opacity=".08"/>')
    out += f'<text x="{cx}" y="{cy+20}" font-family="Georgia, serif" font-size="60" fill="#000" fill-opacity=".28" text-anchor="middle">SAVON NOIR</text>'
    # feuilles
    for i, (x, y, a) in enumerate([(cx + 330, cy + 40, -30), (cx + 380, cy - 10, 10)]):
        out += f'<path d="M{x} {y} q60 -80 140 -60 q-40 90 -140 60Z" fill="#5f7d3b" transform="rotate({a} {x} {y})"/>'
    return out

def earrings(xs=(420, 780), cy=640):
    out = ""
    for x in xs:
        out += shadow(x + 30, cy + 300, 150, 22, .22)
        out += f'<path d="M{x} {cy-320} q-26 0 -26 -30 q0 -30 30 -30" stroke="#c99a3c" stroke-width="7" fill="none"/>'
        out += f'<circle cx="{x}" cy="{cy-250}" r="14" fill="#d9b15a"/><path d="M{x} {cy-236} V{cy-170}" stroke="#c99a3c" stroke-width="5"/>'
        out += f'<clipPath id="ear{x}"><circle cx="{x}" cy="{cy}" r="170"/></clipPath>'
        out += f'<g clip-path="url(#ear{x})"><rect x="{x-180}" y="{cy-180}" width="360" height="360" fill="url(#wx7)"/><rect x="{x-180}" y="{cy-180}" width="360" height="360" fill="url(#spec)"/><rect x="0" y="0" width="{W}" height="{W}" fill="url(#shadeLR)"/></g>'
        out += f'<circle cx="{x}" cy="{cy}" r="170" fill="none" stroke="#d9b15a" stroke-width="16"/><circle cx="{x}" cy="{cy}" r="170" fill="none" stroke="#fff3c8" stroke-width="4" stroke-dasharray="40 200" transform="rotate(-140 {x} {cy})"/>'
    return out

def pouch(cx=600, cy=700, s=1.0, pat="url(#wx6)", cid="pouch"):
    w, h = 620 * s, 360 * s
    l, t = cx - w / 2, cy - h / 2
    body = f"M{l} {t+30*s} Q{l} {t} {l+30*s} {t} H{l+w-30*s} Q{l+w} {t} {l+w} {t+30*s} V{t+h-30*s} Q{l+w} {t+h} {l+w-30*s} {t+h} H{l+30*s} Q{l} {t+h} {l} {t+h-30*s} Z"
    flap = f"M{l} {t+30*s} Q{l} {t} {l+30*s} {t} H{l+w-30*s} Q{l+w} {t} {l+w} {t+30*s} L{cx+40*s} {t+200*s} Q{cx} {t+225*s} {cx-40*s} {t+200*s} Z"
    out = shadow(cx, t + h + 8, w * .55, 30 * s)
    out += shaded(body, pat, cid)
    out += f'<path d="{flap}" fill="#5a3418"/><path d="{flap}" fill="url(#shadeLR)"/><path d="{flap}" fill="url(#shadeTB)"/>'
    out += f'<circle cx="{cx}" cy="{t+190*s}" r="{20*s}" fill="#d9b15a"/><circle cx="{cx-6*s}" cy="{t+184*s}" r="{7*s}" fill="#fff6d8"/>'
    return out

def scarf(cx=600, cy=650):
    path = f"M{cx-380} {cy-170} Q{cx-100} {cy-240} {cx+330} {cy-200} Q{cx+400} {cy} {cx+340} {cy+200} Q{cx} {cy+260} {cx-360} {cy+220} Q{cx-430} {cy} {cx-380} {cy-170} Z"
    folds = "".join(f'<path d="M{cx-380+i*150} {cy-200} q{40} 200 {-20} 420" stroke="#000" stroke-opacity=".16" stroke-width="22" fill="none" filter="url(#blur12)"/>' for i in range(6))
    hl = "".join(f'<path d="M{cx-330+i*150} {cy-190} q40 200 -20 410" stroke="#fff" stroke-opacity=".12" stroke-width="12" fill="none" filter="url(#blur12)"/>' for i in range(6))
    return shadow(cx, cy + 250, 440, 40, .28) + shaded(path, "url(#wx3)", "scarf", folds + hl)

def basket(cx=600, base=960, w=560, h=420):
    l, t = cx - w / 2, base - h
    path = f"M{l} {t} H{l+w} L{l+w-50} {base-20} Q{l+w-60} {base} {l+w-90} {base} H{l+90} Q{l+60} {base} {l+50} {base-20} Z"
    rows = "".join(f'<path d="M{l} {t+y} Q{cx} {t+y+18} {l+w} {t+y}" stroke="#7a5326" stroke-width="16" fill="none" opacity=".55"/>' for y in range(30, h, 34))
    cols = "".join(f'<path d="M{l+x} {t} L{l+x + (x - w/2)*-.09} {base}" stroke="#5c3b17" stroke-width="5" opacity=".35"/>' for x in range(20, int(w), 40))
    stripe = f'<path d="M{l+10} {t+150} Q{cx} {t+170} {l+w-10} {t+150} V{t+200} Q{cx} {t+220} {l+10} {t+200}Z" fill="#8b1e3f" opacity=".85"/>'
    handles = f'<path d="M{l+60} {t+10} C{l+40} {t-200} {l+w-40} {t-200} {l+w-60} {t+10}" stroke="#8a5a2b" stroke-width="22" fill="none" stroke-linecap="round"/>'
    return shadow(cx, base + 6, w * .58, 34) + handles + shaded(path, "#c99a5b", "basket", rows + cols + stripe)

def cushion(cx=600, cy=650, s=1.0):
    w = 640 * s
    path = f"M{cx-w/2} {cy-w/2+40} Q{cx} {cy-w/2+90} {cx+w/2} {cy-w/2+40} Q{cx+w/2-50} {cy} {cx+w/2} {cy+w/2-40} Q{cx} {cy+w/2-90} {cx-w/2} {cy+w/2-40} Q{cx-w/2+50} {cy} {cx-w/2} {cy-w/2+40}Z"
    puff = f'<ellipse cx="{cx-60}" cy="{cy-60}" rx="{w*.42}" ry="{w*.36}" fill="#fff" opacity=".12" filter="url(#blur30)"/>'
    return shadow(cx, cy + w / 2 - 20, w * .55, 36) + shaded(path, "url(#bg1)", "cushion", puff)

def candle(cx=600, base=960):
    w, h = 340, 400
    l, t = cx - w / 2, base - h
    glass = f"M{l} {t} H{l+w} V{base-24} Q{l+w} {base} {l+w-24} {base} H{l+24} Q{l} {base} {l} {base-24} Z"
    out = shadow(cx, base + 4, w * .75, 28)
    out += f'<ellipse cx="{cx}" cy="{t-80}" rx="110" ry="160" fill="#ffcf6b" opacity=".35" filter="url(#blur30)"/>'
    out += shaded(glass, "#2d3b36", "candle", f'<rect x="{l}" y="{t}" width="{w}" height="70" fill="#efe3cf" opacity=".9"/><rect x="{l+24}" y="{t+30}" width="28" height="{h-70}" rx="14" fill="#fff" opacity=".22"/>')
    out += f'<path d="M{cx} {t+10} V{t-30}" stroke="#2a2018" stroke-width="5"/><path d="M{cx} {t-110} q34 50 0 82 q-34 -32 0 -82Z" fill="#ffb238"/><path d="M{cx} {t-80} q14 26 0 46 q-14 -20 0 -46Z" fill="#fff3c4"/>'
    out += f'<rect x="{cx-110}" y="{t+170}" width="220" height="120" rx="6" fill="#f3ead8"/><text x="{cx}" y="{t+230}" font-family="Georgia, serif" font-size="38" fill="#2d3b36" text-anchor="middle">Vétiver</text><text x="{cx}" y="{t+266}" font-family="Helvetica, sans-serif" font-size="14" letter-spacing="3" fill="#2d3b36" opacity=".7" text-anchor="middle">BOUGIE · 200 G</text>'
    return out

def pouch_bag(cx=600, base=980, color="#c8a67a", label="Bissap", sub="Fleurs séchées", ink="#7d1530", window=True):
    w, h = 420, 600
    l, t = cx - w / 2, base - h
    path = f"M{l+20} {t} H{l+w-20} L{l+w} {base-20} Q{l+w} {base} {l+w-20} {base} H{l+20} Q{l} {base} {l} {base-20} Z"
    out = shadow(cx, base + 6, w * .68, 30)
    seal = f'<rect x="{l+10}" y="{t}" width="{w-20}" height="50" fill="#000" opacity=".12"/>' + "".join(f'<path d="M{l+20+i*12} {t} v50" stroke="#000" stroke-opacity=".15" stroke-width="3"/>' for i in range(int((w - 40) / 12)))
    win = ""
    if window:
        win = f'<rect x="{cx-120}" y="{t+330}" width="240" height="200" rx="18" fill="{ink}"/>' + "".join(
            f'<path d="M{cx-110+(i*37)%220} {t+345+(i*53)%170} q14 -10 26 4 q-10 12 -26 -4Z" fill="#b3203f" opacity=".9"/>' for i in range(22)) + f'<rect x="{cx-120}" y="{t+330}" width="240" height="200" rx="18" fill="url(#spec)" opacity=".5"/>'
    out += shaded(path, color, "kraft", seal + win)
    out += f'<text x="{cx}" y="{t+190}" font-family="Georgia, serif" font-size="76" fill="{ink}" text-anchor="middle">{label}</text>'
    out += f'<text x="{cx}" y="{t+240}" font-family="Helvetica, sans-serif" font-size="20" letter-spacing="4" fill="{ink}" opacity=".75" text-anchor="middle">{sub.upper()}</text>'
    return out

def spill(cx, cy, n=40, color="#8b1530", seed=1):
    out = ""
    for i in range(n):
        a = (i * 137.5 + seed * 13) % 360
        r = 30 + (i * 29 % 160)
        x, y = cx + r * math.cos(math.radians(a)), cy + r * .35 * math.sin(math.radians(a))
        out += f'<path d="M{x} {y} q16 -12 30 4 q-12 14 -30 -4Z" fill="{color}" opacity=".9" transform="rotate({a} {x} {y})"/>'
    return out

# ----------------------------------------------------------------- motifs
P = {
    "wx1": wax("wx1", "#0e7a6d", "#e9a21a", "#8b1e3f"),
    "wx2": wax("wx2", "#8b1e3f", "#e9a21a", "#0e7a6d", 72, 12),
    "wx3": wax("wx3", "#1f3c5a", "#f1c453", "#e76f51", 80, -8),
    "wx4": wax("wx4", "#1f3c5a", "#f1c453", "#e76f51"),
    "wx5": wax("wx5", "#1f3c5a", "#e9a21a", "#c2471d", 56),
    "wx5b": wax("wx5b", "#0e7a6d", "#e9a21a", "#8b1e3f", 56),
    "wx6": wax("wx6", "#c2471d", "#1f3c5a", "#f1c453", 60, 20),
    "wx7": wax("wx7", "#8b1e3f", "#e9a21a", "#1f3c5a", 46),
    "bg1": bogolan("bg1"),
}
def d(*keys):
    return "".join(P[k] for k in keys)

imgs = {}
WARM = ("#f8f4ee", "#e6ded3", "#d6cbbd")
COOL = ("#f3f3f1", "#dedcd7", "#cfccc5")
SAND = ("#f6efe4", "#e8d9c3", "#d9c4a5")

imgs["sac-1"] = scene(tote(), d("wx1"), WARM, zoom=1.22)
imgs["sac-2"] = scene(tote(cx=640, base=940, s=1.18) + '<rect x="0" y="0" width="1200" height="1200" fill="#000" opacity=".0"/>', d("wx1"), ("#ece6dc", "#d7cdbf", "#c8bba8"))
imgs["sac-3"] = scene(f'<rect width="1200" height="1200" fill="url(#wx3big)"/><rect width="1200" height="1200" fill="#777" filter="url(#weave)"/><rect width="1200" height="1200" fill="url(#shadeLR)"/><path d="M0 860 H1200 V1200 H0Z" fill="#7b4a24"/><path d="M0 860 H1200 V1200 H0Z" fill="url(#shadeTB)"/><path d="M0 875 H1200" stroke="#f3e6cf" stroke-width="6" stroke-dasharray="26 18"/>', wax("wx3big", "#0e7a6d", "#e9a21a", "#8b1e3f", 220), WARM)
imgs["sac-4"] = scene(tote(s=.92, pat="url(#wx4)", leather="#4a2b14", cid="tote4"), d("wx4"), COOL, zoom=1.25)
imgs["sac-5"] = scene(tote(cx=380, base=900, s=.68, cid="t5a") + tote(cx=830, base=920, s=.72, pat="url(#wx4)", leather="#4a2b14", cid="t5b"), d("wx1", "wx4"), WARM, zoom=1.25)

imgs["robe-1"] = scene(dress(), d("wx2"), WARM, horizon=.9)
imgs["robe-2"] = scene(dress(pat="url(#wx3)", cid="dress2"), d("wx3"), COOL, horizon=.9)
imgs["robe-3"] = scene(f'<g transform="translate(600 640) scale(1.55) translate(-600 -560)">{dress(cid="dress3")}</g>', d("wx2"), WARM, horizon=.95)
imgs["robe-d"] = imgs["robe-1"]

imgs["bracelet-1"] = scene(bracelet(), BEAD_DEFS, SAND, zoom=1.4)
imgs["bracelet-2"] = scene("".join(bead(140 + i * 58, 640 + 18 * math.sin(i * .6), 30, PALETTE[i % 6]) for i in range(17)) + shadow(600, 720, 520, 26, .2), BEAD_DEFS, SAND)
imgs["collier-1"] = scene(necklace(), BEAD_DEFS, ("#f4efe8", "#e0d6c8", "#d3c6b4"), zoom=1.12)
imgs["boucles-1"] = scene(earrings(), d("wx7"), ("#f6f1ea", "#e5dccf", "#d6c9b7"), zoom=1.12)

imgs["karite-1"] = scene(jar() + spill(860, 990, 0), "", SAND, zoom=1.3)
imgs["coco-1"] = scene(bottle() + f'<circle cx="880" cy="930" r="110" fill="#6b4a2b"/><circle cx="880" cy="930" r="110" fill="url(#beadShade)"/><ellipse cx="880" cy="930" rx="80" ry="78" fill="#f7f3e6"/>', BEAD_DEFS, ("#f3f4ee", "#dfe2d6", "#cfd3c4"), zoom=1.18)
imgs["savon-1"] = scene(soap(), "", ("#f1ede6", "#ddd5c9", "#cdc2b2"), zoom=1.3)
imgs["pochette-1"] = scene(pouch(), d("wx6"), WARM, zoom=1.3)
imgs["pochette-2"] = scene(pouch(cy=720, s=.72, cid="pouch2") + '<path d="M420 620 C420 300 780 300 780 620" stroke="#d9b15a" stroke-width="7" fill="none" stroke-dasharray="3 12" stroke-linecap="round"/>', d("wx6"), COOL, zoom=1.2)
imgs["foulard-1"] = scene(scarf(), d("wx3"), WARM, zoom=1.12)
imgs["chemise-1"] = scene(shirt(), d("wx5"), COOL, horizon=.92)
imgs["chemise-2"] = scene(shirt(pat="url(#wx5b)", cid="shirt2"), d("wx5b"), WARM, horizon=.92)

# Maison et épicerie (nouveaux produits)
imgs["panier-1"] = scene(basket(), "", SAND, zoom=1.22)
imgs["coussin-1"] = scene(cushion(), d("bg1"), ("#f3eee6", "#ddd3c4", "#cdbfac"), zoom=1.22)
imgs["bougie-1"] = scene(candle(), "", ("#eef0ec", "#d7dbd3", "#c6cbc0"), zoom=1.3)
imgs["bissap-1"] = scene(pouch_bag() + spill(880, 1000, 34), "", ("#f6ece6", "#e8d3c9", "#dcc0b2"), zoom=1.22)
imgs["miel-1"] = scene(jar(label="Miel", sub="Miel de karité", body="#e6a425", lid="#3a2a1e", label_bg="#fff8e7", ink="#5a3a12", cid="miel", glass=True), "", ("#f7f0e3", "#e9dbc2", "#dcc8a6"), zoom=1.3)
imgs["cafe-1"] = scene(pouch_bag(color="#2b2420", label="Café Touba", sub="Moulu, au djar", ink="#e9c88f", window=False) + "".join(f'<ellipse cx="{860+ (i*47)%180}" cy="{990 + (i*31)%60}" rx="16" ry="11" fill="#4a2c18" transform="rotate({i*40} {860+(i*47)%180} {990+(i*31)%60})"/>' for i in range(16)), "", ("#f1ece6", "#ddd2c6", "#cbbcac"), zoom=1.22)

# ----------------------------------------------------------------- bannières (2400 × 1200)
BW, BH = 2400, 1200

def banner(body, defs, bg, horizon=.78):
    return scene(body, defs, bg, w=BW, h=BH, horizon=horizon)

def place(svg_body, x, y, s):
    return f'<g transform="translate({x} {y}) scale({s}) translate(-600 -600)">{svg_body}</g>'

# Élégance : clair-obscur, une pièce mise en lumière
imgs["hero-elegance-1"] = banner(
    f'<ellipse cx="1700" cy="420" rx="760" ry="600" fill="#fff" opacity=".10" filter="url(#blur30)"/>' + place(tote(cid="he1"), 1700, 640, .95) + place(pouch(cid="he1p", s=.6), 1150, 860, .7),
    d("wx1", "wx6"), ("#3b3430", "#14110f", "#000000"))
imgs["hero-elegance-2"] = banner(
    place(dress(cid="he2a"), 1450, 560, .82) + place(dress(pat="url(#wx3)", cid="he2b"), 1950, 600, .8),
    d("wx2", "wx3"), ("#efe7dd", "#cfc2b1", "#b9a993"), horizon=.92)
imgs["hero-elegance-3"] = banner(
    place(necklace(), 1700, 560, .9) + place(earrings(), 1150, 720, .45),
    BEAD_DEFS + d("wx7"), ("#e9dfd3", "#bfae98", "#a8957c"))

# Marché : table de bois, abondance
WOOD = '<linearGradient id="wood" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#9a6a3c"/><stop offset="1" stop-color="#5e3a1b"/></linearGradient>'
table = f'<rect y="{BH*.74}" width="{BW}" height="{BH*.26}" fill="url(#wood)"/>' + "".join(f'<path d="M0 {BH*.74 + y} Q{BW/2} {BH*.74 + y + 8} {BW} {BH*.74 + y}" stroke="#000" stroke-opacity=".12" stroke-width="3" fill="none"/>' for y in (40, 95, 170, 240))
imgs["hero-marche-1"] = banner(table + place(jar(cid="hm1"), 1300, 650, .75) + place(jar(label="Miel", sub="Miel de karité", body="#e6a425", lid="#3a2a1e", label_bg="#fff8e7", ink="#5a3a12", cid="hm1b", glass=True), 1720, 620, .82) + place(pouch_bag(), 2120, 600, .72) + spill(1900, 1000, 40), WOOD, ("#f9efe0", "#ecd6b4", "#dcc095"))
imgs["hero-marche-2"] = banner(table + place(basket(), 1550, 620, .9) + place(pouch_bag(color="#2b2420", label="Café Touba", sub="Moulu, au djar", ink="#e9c88f", window=False), 2100, 640, .7), WOOD, ("#f4efe3", "#e3d6bb", "#cdbb96"))
imgs["hero-marche-3"] = banner(table + place(bottle(), 1450, 640, .8) + place(soap(), 1950, 760, .6) + place(candle(), 1150, 650, .6), BEAD_DEFS + WOOD, ("#eef1ea", "#d8ddcf", "#c4cab8"))

# Galerie : socles géométriques, lumière franche
def plinth(x, w, h, color="#e9e6e1"):
    return (f'<rect x="{x-w/2}" y="{BH*.82-h}" width="{w}" height="{h}" fill="{color}"/>'
            f'<rect x="{x-w/2}" y="{BH*.82-h}" width="{w}" height="{h}" fill="url(#shadeLR)"/>'
            f'<rect x="{x-w/2}" y="{BH*.82-h-14}" width="{w}" height="14" fill="#fff" opacity=".6"/>')
imgs["hero-galerie-1"] = banner(plinth(1250, 420, 260) + plinth(1750, 380, 420) + plinth(2180, 360, 180) + place(basket(), 1250, 330, .62) + place(candle(), 1750, 210, .5) + place(jar(cid="hg1"), 2180, 430, .5), "", ("#f2f1ee", "#dcdad5", "#c8c5be"), horizon=.82)
imgs["hero-galerie-2"] = banner(plinth(1400, 520, 300, "#d9e2dd") + plinth(2000, 460, 200, "#e8e2d9") + place(cushion(), 1400, 330, .65) + place(tote(cid="hg2"), 2000, 400, .6), d("bg1", "wx1"), ("#eef2ef", "#d5ddd8", "#c1cbc5"), horizon=.82)
imgs["hero-galerie-3"] = banner(plinth(1500, 900, 160, "#ece7df") + place(bracelet(), 1250, 560, .5) + place(earrings(), 1750, 520, .45) + place(pouch(cid="hg3"), 2150, 600, .5), BEAD_DEFS + d("wx7", "wx6"), ("#f6f2ec", "#e2d8cb", "#cfc2b0"), horizon=.82)

# Emplacements publicitaires (1600 × 1000)
def promo(body, defs, bg):
    return scene(body, defs, bg, w=1600, h=1000, horizon=.8)
imgs["promo-mode"] = promo(place(scarf(), 1050, 520, .8), d("wx3"), ("#1f3c5a", "#0f2236", "#08131f"))
imgs["promo-bijoux"] = promo(place(bracelet(), 1000, 470, .85), BEAD_DEFS, ("#8b1e3f", "#4d0f22", "#2a0612"))
imgs["promo-maison"] = promo(place(cushion(), 1050, 520, .75), d("bg1"), ("#e9e1d3", "#c9b99f", "#b29e80"))
imgs["promo-epicerie"] = promo(place(pouch_bag(), 1050, 470, .8) + spill(1250, 880, 30), "", ("#f3d9cf", "#d9a796", "#c58b77"))

for name, content in imgs.items():
    with open(os.path.join(OUT, f"{name}.svg"), "w") as f:
        f.write(content)
print(len(imgs), "SVG")
