"""Audit d'accessibilité et de mise en page des quatre fronts : vitrine, back-office, console d'administration, site public.

Pour chaque page, à chaque largeur (320 à 1 440 px) et dans chaque thème proposé par le front :
- axe-core (WCAG 2.0, 2.1 et 2.2 niveaux A et AA, bonnes pratiques) ;
- débordement horizontal ;
- cibles tactiles sous la taille minimale (24 px, WCAG 2.2 AA ; 44 px signalé sans faire échouer) ;
- erreurs et avertissements de la console, réponses 5xx, images cassées.

Le back-office et la console sont des applications à une page qui appellent l'API : elles sont servies telles quelles et
leurs appels sont simulés dans le navigateur (voir `fake_api`), aucune pile n'est nécessaire. La vitrine s'appuie sur
l'API de démonstration de `apps/vitrine/perf`. Le site public est statique.

Usage, depuis la racine, une fois les fronts construits et servis (voir docs/accessibilite.md) :

    pip install playwright && playwright install chromium
    python3 tools/qa/audit.py [--only backoffice,landing] [--widths 320,1440]

Les adresses se changent par BUTIKI_VITRINE_URL, BUTIKI_BACKOFFICE_URL, BUTIKI_ADMIN_URL et BUTIKI_LANDING_URL.
Code de sortie : 0 sans violation, 1 sinon. Le détail est écrit dans tools/qa/out/audit.json.
"""

import argparse
import json
import os
import re
import sys

from playwright.sync_api import sync_playwright

AXE = open(os.environ.get("AXE_JS", "node_modules/axe-core/axe.min.js"), encoding="utf-8").read()
WIDTHS = [320, 390, 768, 1024, 1440]
MIN_TARGET = 24  # WCAG 2.2, critère 2.5.8 (niveau AA) : en dessous, l'audit échoue
COMFORT_TARGET = 44  # taille recommandée au doigt : signalée, sans faire échouer
OUT = "tools/qa/out"

SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
ORDER_ID = "0193a8f2-7c1e-7d4a-9b1c-dddddddddddd"
PRODUCT_ID = "0193a8f2-7c1e-7d4a-9b1c-cccccccccccc"
DEMO_PRODUCT = "10000000-0000-4000-8000-000000000002"
RENEWAL_TOKEN = "A" * 32 + "." + "B" * 22
# Blocage volontaire des service workers pendant l'audit (service_workers="block") : avertissement journalisé, sans intérêt.
SW_BLOCKED = "Service Worker registration blocked by Playwright"

# --------------------------------------------------------------------------------------------------------------------
# API simulée du back-office et de la console : un jeu de données minimal, suffisant pour afficher chaque écran.
# --------------------------------------------------------------------------------------------------------------------


def _page(items):
    return {"items": items, "page": 0, "size": 20, "totalItems": len(items), "totalPages": 1 if items else 0}


_ORDER = {
    "id": ORDER_ID, "number": "BK-1042", "status": "PAID", "paymentMethod": "WAVE", "createdAt": "2026-12-10T09:30:00Z",
    "customerName": "Awa Traoré", "customerPhone": "+2250712345678", "itemCount": 3, "totalAmount": 25000, "currency": "XOF",
}
_PRODUCT = {
    "id": PRODUCT_ID, "name": "Robe en wax", "description": "Coton imprimé.", "priceAmount": 15000, "currency": "XOF",
    "status": "ACTIVE", "stockQuantity": 2, "lowStock": True, "lowStockThreshold": 3, "attributes": {"Matière": "Wax"},
    "variants": [
        {"id": "v1", "options": {"Taille": "M"}, "stockQuantity": 1},
        {"id": "v2", "options": {"Taille": "L"}, "priceAmount": 16000, "stockQuantity": 1},
    ],
    "images": [], "version": 4,
}
_SALES = {"since": "2026-12-10T00:00:00Z", "orderCount": 2, "revenue": 15000}
DATA = {
    "/me": {"accountId": "a", "roles": ["CUSTOMER", "SHOP_OWNER"], "shopId": SHOP_ID},
    f"/shops/{SHOP_ID}": {
        "id": SHOP_ID, "slug": "chez-awa", "name": "Chez Awa", "status": "DRAFT", "country": "CI", "currency": "XOF",
        "template": "GENERAL", "theme": {"revision": 1, "primaryColor": "#3a2fa8"}, "legalComplete": True,
    },
    f"/shops/{SHOP_ID}/legal": {"sellerName": "Awa", "address": "Cocody Riviera 2", "email": "a@b.ci", "phone": "+2250712345678"},
    f"/shops/{SHOP_ID}/dashboard": {
        "currency": "XOF", "timeZone": "Africa/Abidjan", "generatedAt": "2026-12-10T10:00:00Z", "today": _SALES,
        "week": {**_SALES, "orderCount": 7, "revenue": 98500},
        "toHandle": {"total": 3, "awaitingCashOnDelivery": 1, "paid": 1, "preparing": 1},
        "lowStock": {"total": 1, "items": [{"id": "p1", "name": "Sandales", "stockQuantity": 0, "threshold": 5}]},
    },
    f"/shops/{SHOP_ID}/orders": _page([
        _ORDER,
        {**_ORDER, "id": "o2", "number": "BK-1041", "status": "PENDING_PAYMENT", "paymentMethod": "CASH_ON_DELIVERY"},
    ]),
    f"/shops/{SHOP_ID}/orders/{ORDER_ID}": {
        **_ORDER, "customer": {"name": "Awa Traoré", "phone": "+2250712345678"},
        "delivery": {"method": "HOME", "area": "Koumassi", "landmark": "Près de la pharmacie", "feeAmount": 1500, "free": False},
        "lines": [{"productId": "p1", "name": "Robe wax", "variantLabel": "M", "quantity": 2, "unitPriceAmount": 10000, "totalAmount": 20000}],
        "subtotalAmount": 23500, "deliveryAmount": 1500,
        "history": [
            {"to": "PENDING_PAYMENT", "actor": "CUSTOMER", "changedAt": "2026-12-10T09:30:00Z"},
            {"from": "PENDING_PAYMENT", "to": "PAID", "actor": "SYSTEM", "changedAt": "2026-12-10T09:31:00Z"},
        ],
        "nextStatuses": ["PREPARING"],
    },
    f"/shops/{SHOP_ID}/refunds": [],
    f"/shops/{SHOP_ID}/products": _page([
        _PRODUCT,
        {**_PRODUCT, "id": "p2", "name": "Pagne kita", "status": "DRAFT", "lowStock": False, "stockQuantity": 20},
    ]),
    f"/shops/{SHOP_ID}/products/{PRODUCT_ID}": _PRODUCT,
    f"/shops/{SHOP_ID}/categories": [{"id": "c1", "name": "Robes", "position": 0}],
    f"/shops/{SHOP_ID}/delivery": {
        "pickup": True, "cashOnDelivery": True, "paymentMethods": ["CASH_ON_DELIVERY"], "onlinePayments": [],
        "zones": [{"id": "z1", "name": "Abidjan sud", "areas": ["Koumassi", "Port-Bouët"], "feeAmount": 1500, "delay": "24 h"}],
    },
    f"/shops/{SHOP_ID}/payment-account": {"status": "READY", "payoutNumberMasked": "+225 07 ** ** 34 56"},
    f"/shops/{SHOP_ID}/payment-account/options": {
        "cities": [{"id": "abidjan", "name": "Abidjan", "municipalities": [{"id": "cocody", "name": "Cocody"}]}],
        "categories": [{"id": "retail", "name": "Commerce", "activities": [{"id": "clothing", "name": "Vêtements"}]}],
    },
    f"/shops/{SHOP_ID}/subscription": {
        "status": "TRIALING", "planCode": "ESSENTIEL", "planName": "Essentiel", "trialEndsAt": "2027-01-01T00:00:00Z",
        "paymentAvailable": True, "publishable": True,
        "pricing": {"currency": "XOF", "amount": 5000, "feeAmount": 153, "grossAmount": 5153},
        "quotas": {"products": {"used": 4, "max": 50}, "maxStaff": 1},
    },
    f"/shops/{SHOP_ID}/invoices": [{
        "id": "i1", "number": "BTK-2027-000001", "totalAmount": 5000, "currency": "XOF", "pdfAvailable": True,
        "issuedAt": "2027-01-01T00:00:00Z", "periodStart": "2027-01-01T00:00:00Z", "periodEnd": "2027-02-01T00:00:00Z",
    }],
}


def fake_api(session):
    """Réponses simulées pour une session : « owner » (boutique ouverte), « noshop » (compte sans boutique), « none »."""

    def handle(route):
        req = route.request
        path = re.sub(r"^https?://[^/]+/api", "", req.url).split("?")[0]
        problem = json.dumps({"status": 401, "code": "auth.required"})
        if path == "/auth/csrf":
            return route.fulfill(status=204)
        if path in ("/me", "/auth/refresh") and session == "none":
            return route.fulfill(status=401, content_type="application/json", body=problem)
        if path == "/me" and session == "noshop":
            return route.fulfill(json={"accountId": "a", "roles": ["CUSTOMER"]})
        if req.method == "GET" and path in DATA:
            return route.fulfill(json=DATA[path])
        if path == "/auth/refresh":
            return route.fulfill(status=204)
        route.fulfill(status=404, content_type="application/json", body=json.dumps({"status": 404, "code": "not-found"}))

    return handle


# --------------------------------------------------------------------------------------------------------------------
# Pages auditées. Pour les fronts à API simulée, chaque route porte sa session (voir fake_api). `themes` : thèmes
# réellement proposés par le front (seul le site public a un thème sombre).
# --------------------------------------------------------------------------------------------------------------------

LANDING_PAGES = ["", "tarifs", "exemples", "aide", "aide/paiement-wave", "cgu", "confidentialite", "mentions"]
LANDING_ROUTES = [f"/{p}/" if p else "/" for p in LANDING_PAGES] + [f"/en/{p}/" if p else "/en/" for p in LANDING_PAGES]

TARGETS = {
    "vitrine": {
        "env": "BUTIKI_VITRINE_URL", "default": "http://demo.localhost:3000", "themes": ["light"],
        "routes": [
            "/", "/produits", f"/produits/{DEMO_PRODUCT}", "/panier", "/commande", "/a-propos", "/contact",
            "/suivi/inconnu", "/introuvable",
        ],
    },
    "backoffice": {
        "env": "BUTIKI_BACKOFFICE_URL", "default": "http://localhost:4174", "themes": ["light"],
        "routes": [
            ("/connexion", "none"), ("/bienvenue", "none"), ("/bienvenue/boutique", "noshop"), (f"/r/{RENEWAL_TOKEN}", "none"),
            ("/", "owner"), ("/commandes", "owner"), (f"/commandes/{ORDER_ID}", "owner"), (f"/commandes/{ORDER_ID}/bon", "owner"),
            ("/produits", "owner"), ("/produits/nouveau", "owner"), (f"/produits/{PRODUCT_ID}", "owner"),
            ("/apparence", "owner"), ("/livraison", "owner"), ("/paiements", "owner"), ("/offres", "owner"),
            ("/parametres", "owner"), ("/introuvable", "owner"),
        ],
    },
    "admin": {
        "env": "BUTIKI_ADMIN_URL", "default": "http://localhost:4175", "themes": ["light"],
        "routes": [("/", "owner")],
    },
    "landing": {
        "env": "BUTIKI_LANDING_URL", "default": "http://localhost:3002", "themes": ["light", "dark"],
        "routes": LANDING_ROUTES,
    },
}

TARGETS_JS = """([min, comfort]) => [...document.querySelectorAll('a[href], button, input:not([type=hidden]), select, textarea, [role=checkbox], [role=switch], [role=radio], [role=tab], [role=combobox], summary')]
  .filter(e => { const r = e.getBoundingClientRect(); const s = getComputedStyle(e); return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && !e.closest('[aria-hidden=true]') && !e.closest('.sr-only') })
  .filter(e => !(e.tagName === 'A' && getComputedStyle(e).display === 'inline' && e.closest('p,li,dd,span')))
  .map(e => { const r = e.getBoundingClientRect(); const host = e.closest('label') || e; const h = host.getBoundingClientRect();
     const a = getComputedStyle(e, '::after'); const ext = a.content !== 'none' && a.position === 'absolute' ? 10 : 0;
     return { w: Math.round(Math.max(r.width, h.width) + ext), h: Math.round(Math.max(r.height, h.height) + ext), t: (e.getAttribute('aria-label') || e.textContent || e.id || e.getAttribute('role') || '').trim().slice(0, 30) } })
  .filter(x => x.w < comfort || x.h < comfort)
  .map(x => ({ ...x, strict: x.w < min || x.h < min }))"""

AXE_JS = """async () => (await axe.run(document, {runOnly: ['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa','best-practice']}))
  .violations.map(v => v.id + ' x' + v.nodes.length + ' ' + v.nodes.slice(0, 2).map(n => n.target.join(' ')).join(' | '))"""


def file_name(s):
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-") or "accueil"


def audit_target(browser, name, cfg, widths, report):
    base = os.environ.get(cfg["env"], cfg["default"]).rstrip("/")
    for theme in cfg["themes"]:
        for w in widths:
            mobile = w < 768
            ctx = browser.new_context(
                viewport={"width": w, "height": 820}, is_mobile=mobile, has_touch=mobile,
                color_scheme=theme, reduced_motion="reduce",
                # Les service workers de la PWA reprennent la main sur les lectures de l'API après la première page :
                # leurs requêtes échappent à page.route, l'API simulée n'est plus appelée et les écrans s'affichent
                # en erreur. L'audit vérifie les écrans, pas le cache hors ligne (couvert par les tests du worker).
                service_workers="block",
            )
            ctx.add_init_script(f"try{{localStorage.setItem('butiki-theme','{theme}')}}catch(e){{}}")
            ctx.add_cookies([{"name": "XSRF-TOKEN", "value": "jeton", "url": base}])
            page = ctx.new_page()
            here = {"label": ""}

            def note(text):
                report["console"].append(f"{here['label']} : {text}")

            # Le navigateur journalise tout refus HTTP ; les 401 et 404 sont ici voulus (session fermée, adresse inconnue).
            expected = re.compile(r"Failed to load resource.*\b(401|404)\b")
            page.on("console", lambda m: note(f"{m.type}: {m.text[:160]}") if m.type in ("error", "warning") and not expected.search(m.text) and SW_BLOCKED not in m.text else None)
            page.on("pageerror", lambda e: note(f"pageerror: {str(e)[:160]}"))
            page.on("response", lambda r: note(f"HTTP {r.status} {r.url[:100]}") if r.status >= 500 else None)
            for entry in cfg["routes"]:
                route, session = entry if isinstance(entry, tuple) else (entry, None)
                here["label"] = f"{name} {route} ({w} px, {theme})"
                if session:
                    page.unroute_all()
                    page.route(re.compile(r"/api/"), fake_api(session))
                page.goto(base + route, wait_until="networkidle")
                # Fait apparaître les sections révélées au défilement, puis revient en haut.
                page.evaluate("window.scrollTo(0, document.body.scrollHeight)")
                page.wait_for_timeout(150)
                page.evaluate("window.scrollTo(0, 0)")
                page.wait_for_timeout(250)
                over = page.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth")
                if over > 0:
                    report["overflow"].append(f"{here['label']} : {over} px")
                for t in page.evaluate(TARGETS_JS, [MIN_TARGET, COMFORT_TARGET])[:6]:
                    key = "targets" if t["strict"] else "targets_comfort"
                    report[key].append(f"{here['label']} : {t['t']!r} {t['w']}x{t['h']}")
                bad = page.evaluate("[...document.images].filter(i => i.complete && i.naturalWidth === 0).map(i => i.src)")
                if bad:
                    report["images"].append(f"{here['label']} : {bad[:3]}")
                page.add_script_tag(content=AXE)
                for v in page.evaluate(AXE_JS):
                    report["axe"].append(f"{here['label']} : {v}")
                if os.environ.get("BUTIKI_SHOTS") and w in (320, 1440):
                    page.screenshot(path=f"{OUT}/{name}-{theme}-{w}-{file_name(route)}.png")
            ctx.close()


def main():
    ap = argparse.ArgumentParser(description="Audit d'accessibilité des fronts Butiki.")
    ap.add_argument("--only", default=",".join(TARGETS), help="fronts à auditer, séparés par des virgules")
    ap.add_argument("--widths", default=",".join(map(str, WIDTHS)), help="largeurs en pixels")
    args = ap.parse_args()
    widths = [int(x) for x in args.widths.split(",")]
    report = {"axe": [], "overflow": [], "targets": [], "images": [], "console": [], "targets_comfort": []}
    os.makedirs(OUT, exist_ok=True)
    with sync_playwright() as p:
        browser = p.chromium.launch(**({"executable_path": os.environ["CHROME"]} if os.environ.get("CHROME") else {}))
        for name in args.only.split(","):
            audit_target(browser, name, TARGETS[name], widths, report)
        browser.close()
    failures = 0
    for key, items in report.items():
        items[:] = sorted(set(items))
        print(f"{key} : {len(items)}")
        for line in items[:40]:
            print("  ", line)
        if key != "targets_comfort":
            failures += len(items)
    json.dump(report, open(f"{OUT}/audit.json", "w", encoding="utf-8"), indent=1, ensure_ascii=False)
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
