import os, sys, glob, re
from playwright.sync_api import sync_playwright
from PIL import Image
SRC, OUT = sys.argv[1], sys.argv[2]
os.makedirs(OUT, exist_ok=True)
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome")
    pg = b.new_page()
    for f in sorted(glob.glob(f"{SRC}/*.svg")):
        name = os.path.basename(f)[:-4]
        svg = open(f).read()
        w, h = map(int, re.search(r'viewBox="0 0 (\d+) (\d+)"', svg).groups())
        pg.set_viewport_size({"width": w, "height": h})
        pg.set_content(f'<html><body style="margin:0">{svg}</body></html>')
        pg.wait_for_timeout(50)
        png = f"/tmp/studio/{name}.png"
        pg.screenshot(path=png, clip={"x": 0, "y": 0, "width": w, "height": h})
        im = Image.open(png).convert("RGB")
        target = 1000 if w == h else 2000 if w == 2400 else 1400
        im = im.resize((target, round(h * target / w)), Image.LANCZOS)
        im.save(f"{OUT}/{name}.webp", "WEBP", quality=78, method=6)
    b.close()
tot = sum(os.path.getsize(f) for f in glob.glob(f"{OUT}/*.webp"))
print(len(glob.glob(f"{OUT}/*.webp")), "WebP", round(tot/1024), "Ko")
