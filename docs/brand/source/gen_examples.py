"""Illustrations d'exemple (SVG légers) pour les produits du prototype. Ce ne sont pas de vraies photos."""
import os, sys

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)

def wax(pid, a, b, c):
    """Motif de pagne : cercles et losanges répétés."""
    return f'''<pattern id="{pid}" width="44" height="44" patternUnits="userSpaceOnUse">
<rect width="44" height="44" fill="{a}"/><circle cx="11" cy="11" r="8" fill="{b}"/><circle cx="11" cy="11" r="3.5" fill="{c}"/>
<circle cx="33" cy="33" r="8" fill="{b}"/><circle cx="33" cy="33" r="3.5" fill="{c}"/><path d="M33 4 41 11 33 18 25 11Z" fill="{c}" opacity=".85"/><path d="M11 26 19 33 11 40 3 33Z" fill="{c}" opacity=".85"/></pattern>'''

def svg(bg, body, defs=""):
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 800" width="800" height="800"><defs>{defs}<radialGradient id="sh" cx=".5" cy=".5" r=".5"><stop offset="0" stop-color="#000" stop-opacity=".18"/><stop offset="1" stop-color="#000" stop-opacity="0"/></radialGradient></defs><rect width="800" height="800" fill="{bg}"/>{body}</svg>\n'''

shadow = lambda cx=400, cy=600, rx=230: f'<ellipse cx="{cx}" cy="{cy}" rx="{rx}" ry="26" fill="url(#sh)"/>'

def tote(x=400, y=420, s=1.0, pat="url(#w1)", strap="#7a4a1f"):
    w, h = 360 * s, 340 * s
    l, t = x - w / 2, y - h / 2
    return (f'<path d="M{l+w*.28} {t+8} C{l+w*.28} {t-150*s} {l+w*.72} {t-150*s} {l+w*.72} {t+8}" fill="none" stroke="{strap}" stroke-width="{18*s}" stroke-linecap="round"/>'
            f'<path d="M{l} {t} H{l+w} L{l+w-18*s} {t+h} H{l+18*s} Z" fill="{pat}"/>'
            f'<path d="M{l} {t} H{l+w} V{t+34*s} H{l} Z" fill="{strap}" opacity=".9"/>')

imgs = {}
d1 = wax("w1", "#0f766e", "#f5b83d", "#7a1f3d")
imgs["sac-1"] = svg("#efe9e1", shadow() + tote(), d1)
imgs["sac-2"] = svg("#e7e1d8", shadow() + tote(s=1.0, pat="url(#w1)") + '<rect x="250" y="330" width="300" height="200" rx="16" fill="#0b5d56" opacity=".55"/><text x="400" y="445" font-family="system-ui" font-size="30" fill="#fff" text-anchor="middle" opacity=".9">Poche intérieure</text>', d1)
imgs["sac-3"] = svg("#0f766e", '<rect width="800" height="800" fill="url(#w2)"/><path d="M0 560 H800 V800 H0Z" fill="#7a4a1f"/><path d="M0 560 H800" stroke="#f5b83d" stroke-width="6" stroke-dasharray="18 14"/>', wax("w2", "#0f766e", "#f5b83d", "#7a1f3d").replace('width="44" height="44"', 'width="120" height="120"').replace('patternUnits="userSpaceOnUse">', 'patternUnits="userSpaceOnUse" patternTransform="scale(2.7)">'))
imgs["sac-4"] = svg("#f3eee7", shadow(cy=565, rx=180) + tote(s=0.8, pat="url(#w3)", strap="#5b3416"), wax("w3", "#1d3557", "#f1c453", "#e76f51"))
imgs["sac-5"] = svg("#ece6dd", shadow(250, 568, 120) + tote(250, 470, .55) + shadow(560, 568, 120) + tote(560, 470, .55, "url(#w3)", "#5b3416"), d1 + wax("w3", "#1d3557", "#f1c453", "#e76f51"))

def dress(pat, bg, extra=""):
    return svg(bg, shadow(cy=680, rx=170) + f'<path d="M330 150 Q400 190 470 150 L520 250 L470 270 L490 660 Q400 690 310 660 L330 270 L280 250Z" fill="{pat}"/><path d="M330 150 Q400 190 470 150" fill="none" stroke="#00000022" stroke-width="6"/>' + extra, wax("w4", "#7a1f3d", "#f5b83d", "#0f766e") + wax("w5", "#264653", "#e9c46a", "#f4a261"))
imgs["robe-1"] = dress("url(#w4)", "#f1ebe3")
imgs["robe-2"] = dress("url(#w5)", "#ebe5dc")
imgs["robe-3"] = dress("url(#w4)", "#e9e2d8", '<path d="M330 420 H480" stroke="#3a2a1a" stroke-width="22"/>')

imgs["bracelet-1"] = svg("#efe8df", shadow(cy=575, rx=190) + "".join(f'<circle cx="{400+190*__import__("math").cos(i*0.314)}" cy="{420+120*__import__("math").sin(i*0.314)}" r="20" fill="{["#f5b83d","#7a1f3d","#0f766e","#264653"][i%4]}"/>' for i in range(20)))
imgs["bracelet-2"] = svg("#e9e1d6", "".join(f'<circle cx="{120+i*56}" cy="400" r="26" fill="{["#f5b83d","#7a1f3d","#0f766e","#264653"][i%4]}"/>' for i in range(11)) + '<path d="M90 400 H710" stroke="#5b3416" stroke-width="4"/>')
imgs["karite-1"] = svg("#f2ece2", shadow(cy=655, rx=150) + '<rect x="280" y="330" width="240" height="320" rx="30" fill="#f6e7c8"/><rect x="270" y="290" width="260" height="70" rx="16" fill="#7a4a1f"/><rect x="310" y="440" width="180" height="110" rx="10" fill="#fff" opacity=".85"/><text x="400" y="505" font-family="system-ui" font-size="30" font-weight="600" fill="#5b3416" text-anchor="middle">Karité</text>')
imgs["robe-d"] = imgs["robe-1"]
imgs["foulard-1"] = svg("#efe9e1", shadow(cy=620, rx=220) + '<path d="M170 300 L630 260 L600 560 L200 600Z" fill="url(#w5)"/>', wax("w5", "#264653", "#e9c46a", "#f4a261"))

import math
# Pochette : petit sac sans anses longues
d6 = wax("w6", "#e76f51", "#264653", "#f1c453")
def pouch(x=400, y=430, s=1.0, pat="url(#w6)"):
    w, h = 420 * s, 240 * s
    l, t = x - w / 2, y - h / 2
    return (f'<rect x="{l}" y="{t}" width="{w}" height="{h}" rx="{22*s}" fill="{pat}"/>'
            f'<path d="M{l} {t+22*s} Q{x} {t+150*s} {l+w} {t+22*s}" fill="#5b3416" opacity=".85"/>'
            f'<circle cx="{x}" cy="{t+92*s}" r="{12*s}" fill="#f1c453"/>')
imgs["pochette-1"] = svg("#f2ece4", shadow(cy=575, rx=220) + pouch(), d6)
imgs["pochette-2"] = svg("#ebe4da", shadow(cy=560, rx=150) + pouch(400, 450, .62) + '<path d="M270 385 Q400 200 530 385" fill="none" stroke="#c9a227" stroke-width="5" stroke-dasharray="2 9" stroke-linecap="round"/>', d6)
# Collier
imgs["collier-1"] = svg("#efe7dc", "".join(f'<circle cx="{400+230*math.cos(math.pi*(0.15+0.7*i/24))}" cy="{220+260*math.sin(math.pi*(0.15+0.7*i/24))}" r="{15 if i%6 else 24}" fill="{["#f5b83d","#7a1f3d","#0f766e","#264653"][i%4]}"/>' for i in range(25)))
# Savon noir
imgs["savon-1"] = svg("#ece6dc", shadow(cy=560, rx=200) + '<rect x="230" y="360" width="340" height="190" rx="40" fill="#3b302a"/><rect x="250" y="372" width="300" height="40" rx="20" fill="#ffffff14"/><path d="M300 330 q20 -40 40 0 M380 320 q20 -40 40 0 M460 330 q20 -40 40 0" stroke="#3b302a55" stroke-width="5" fill="none"/>')
# Boucles d'oreilles
d9 = wax("w9", "#7a1f3d", "#f5b83d", "#264653")
imgs["boucles-1"] = svg("#f1eadf", "".join(f'<path d="M{x} 230 v70" stroke="#c9a227" stroke-width="6"/><circle cx="{x}" cy="300" r="12" fill="#c9a227"/><circle cx="{x}" cy="420" r="110" fill="url(#w9)"/><circle cx="{x}" cy="420" r="110" fill="none" stroke="#c9a227" stroke-width="8"/>' for x in (270, 530)), d9)
# Chemise
def shirt(pat, bg):
    return svg(bg, shadow(cy=650, rx=190) + f'<path d="M320 170 L360 150 Q400 175 440 150 L480 170 L590 250 L545 320 L500 290 L500 630 H300 L300 290 L255 320 L210 250Z" fill="{pat}"/><path d="M360 150 L400 215 L440 150" fill="none" stroke="#00000033" stroke-width="6"/><path d="M400 215 V630" stroke="#00000022" stroke-width="4"/>' + "".join(f'<circle cx="400" cy="{260+i*80}" r="6" fill="#f5f0e6"/>' for i in range(5)), wax("w10", "#1d3557", "#f1c453", "#e76f51") + wax("w11", "#0f766e", "#f5b83d", "#7a1f3d"))
imgs["chemise-1"] = shirt("url(#w10)", "#efe9e0")
imgs["chemise-2"] = shirt("url(#w11)", "#e9e3da")
# Huile de coco
imgs["coco-1"] = svg("#eef0e8", shadow(cy=650, rx=130) + '<rect x="330" y="300" width="140" height="350" rx="34" fill="#f8f4e6" stroke="#d9d2bd" stroke-width="4"/><rect x="365" y="230" width="70" height="80" rx="10" fill="#6b8e3a"/><rect x="345" y="430" width="110" height="120" rx="10" fill="#6b8e3a"/><text x="400" y="500" font-family="system-ui" font-size="26" font-weight="600" fill="#fff" text-anchor="middle">Coco</text>')
# Bannière de la boutique (large)
imgs["banniere"] = f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1600 900" width="1600" height="900"><defs>{wax("wb", "#0f766e", "#f5b83d", "#7a1f3d").replace('width="44" height="44"', 'width="88" height="88"').replace('patternUnits="userSpaceOnUse">', 'patternUnits="userSpaceOnUse" patternTransform="scale(2)">')}{wax("w3", "#1d3557", "#f1c453", "#e76f51")}{d1}<radialGradient id="sh" cx=".5" cy=".5" r=".5"><stop offset="0" stop-color="#000" stop-opacity=".18"/><stop offset="1" stop-color="#000" stop-opacity="0"/></radialGradient></defs><rect width="1600" height="900" fill="#efe8de"/><path d="M1000 0 H1600 V900 H820Z" fill="url(#wb)"/>{shadow(900, 760, 220)}{tote(900, 560, 1.0)}{shadow(1250, 760, 170)}{tote(1250, 600, .75, "url(#w3)", "#5b3416")}</svg>'''

for name, content in imgs.items():
    with open(os.path.join(OUT, f"{name}.svg"), "w") as fh:
        fh.write(content)
print(len(imgs), "illustrations", sum(len(v) for v in imgs.values()) // 1024, "Ko")
