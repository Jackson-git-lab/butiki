"""Audit de la maquette : axe, débordements, typographie française, cibles tactiles, erreurs console.

Lancer `pnpm dev`, puis depuis la racine : `pip install playwright && playwright install chromium && npm i --no-save axe-core && python3 tools/qa/audit.py`.
"""
"""Audit complet du prototype Butiki : toutes les adresses, largeurs, thèmes."""
import json, os, sys
from playwright.sync_api import sync_playwright

BASE = os.environ.get("BUTIKI_URL", "http://localhost:5173/")
AXE = open(os.environ.get("AXE_JS", "node_modules/axe-core/axe.min.js")).read()
ROUTES = [
    # Site public
    "#/site", "#/site/tarifs", "#/site/exemples", "#/site/aide", "#/site/aide/connecter-wave", "#/site/aide/zz", "#/site/cgu", "#/site/confidentialite", "#/site/mentions",
    # Création de boutique
    "#/bienvenue", "#/inscription", "#/connexion",
    # Espace commerçant
    "#/", "#/commandes", "#/commandes?vue=a_traiter", "#/commandes/1048", "#/commandes/1046", "#/commandes/1043", "#/commandes/1041",
    "#/produits", "#/produits/nouveau", "#/produits/p1", "#/produits/p4", "#/produits/p5",
    "#/commandes/nouvelle", "#/clients", "#/statistiques", "#/marketing", "#/apparence", "#/messages", "#/livraison", "#/parametres",
    "#/paiements", "#/offres", "#/composants", "#/inconnu", "#/commandes/9999",
    # Administration et support
    "#/admin", "#/admin/boutiques", "#/admin/boutiques/b6", "#/admin/boutiques/b1", "#/admin/moderation", "#/admin/verifications", "#/admin/paiements",
    "#/admin/offres", "#/admin/equipe", "#/admin/journal", "#/support", "#/support/boutiques/b4",
    # Boutique côté client
    "#/boutique", "#/boutique/collection", "#/boutique/collection/Mode", "#/boutique/produit/p1", "#/boutique/produit/p4",
    "#/boutique/produit/p11", "#/boutique/panier", "#/boutique/commande", "#/boutique/commande/paiement",
    "#/boutique/paiement?etat=attente", "#/boutique/suivi/exemple", "#/boutique/bientot", "#/boutique/a-propos",
    "#/boutique/contact", "#/boutique/livraison-retours", "#/boutique/compte", "#/boutique/produit/zz", "#/boutique/favoris", "#/boutique/signaler", "#/boutique/conditions",
    # Les deux autres modèles de boutique (« @modèle » = réglage appliqué avant la page)
    "#/boutique@alimentation", "#/boutique/collection@alimentation", "#/boutique/produit/p4@alimentation", "#/boutique/favoris@alimentation",
    "#/boutique@general", "#/boutique/collection/Mode@general", "#/boutique/produit/p1@general",
    # Boutique en anglais (Ouganda) et pages d'erreur
    # Espace commerçant en anglais (pays anglophone)
    "#/@en", "#/commandes@en", "#/commandes/1048@en", "#/produits/p1@en", "#/parametres@en", "#/paiements@en", "#/messages@en", "#/offres@en", "#/connexion@en",
    "#/boutique@en", "#/boutique/produit/p4@en", "#/boutique/conditions@en", "#/boutique/xyz", "#/boutique/indisponible",
    # Imprimés et hors connexion
    "#/commandes/1047/bon", "#/affiche", "#/hors-ligne",
]
if len(sys.argv) > 1:
    ROUTES = [r for r in ROUTES if any(k in r for k in sys.argv[1].split(","))]
WIDTHS = [320, 390, 768, 1024, 1440]

TYPO_JS = r"""() => {
  if (document.documentElement.lang === 'en') return [];
  const out = []; const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  let n; while ((n = w.nextNode())) {
    const p = n.parentElement; if (!p || p.closest('script,style,svg,[aria-hidden=true],[data-sms]')) continue;
    const t = n.textContent; if (!t.trim()) continue;
    const bad = [
      [/[^\s  ] [:;!?»%]/, 'espace normale avant ponctuation'],
      [/[A-Za-zÀ-ÿ)][;!?»](?=\s|$)/, 'pas d’espace avant ponctuation'],
      [/[A-Za-zÀ-ÿ)]:(?=\s|$)/, 'pas d’espace avant deux-points'],
      [/« /, 'espace normale après «'],
      [/n° /, 'espace normale après n°'],
      [/\d \d{3}\b(?! ?FCFA)/, 'nombre coupé par une espace normale'],
      [/\.\.\./, 'trois points au lieu de …'],
      [/ - /, 'tiret court entre espaces'],
      [/'/, 'apostrophe droite'],
      [/\\u[0-9a-fA-F]{4}/, 'séquence \\u affichée telle quelle'],
    ];
    for (const [re, why] of bad) if (re.test(t)) { out.push(why + ' | ' + t.trim().slice(0, 70)); }
  }
  return [...new Set(out)].slice(0, 12);
}"""

TARGETS_JS = """() => [...document.querySelectorAll('a[href], button, input:not([type=hidden]), select, textarea, [role=checkbox], [role=switch], [role=radio], [role=tab], [role=combobox], summary')]
  .filter(e => { const r = e.getBoundingClientRect(); const s = getComputedStyle(e); return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && !e.closest('[aria-hidden=true]') && !e.closest('.sr-only') })
  .filter(e => !(e.tagName === 'A' && getComputedStyle(e).display === 'inline' && e.closest('p,li,dd,span')))
  .map(e => { const r = e.getBoundingClientRect(); const host = e.closest('label') || e; const h = host.getBoundingClientRect();
     const a = getComputedStyle(e, '::after'); const ext = a.content !== 'none' && a.position === 'absolute' ? 10 : 0;
     return { w: Math.max(r.width, h.width) + ext, h: Math.max(r.height, h.height) + ext, t: (e.getAttribute('aria-label') || e.textContent || e.id || e.getAttribute('role') || '').trim().slice(0,30) } })
  .filter(x => x.w < 24 || x.h < 24)"""

R = {"overflow": [], "axe": [], "typo": {}, "targets": [], "titles": {}, "console": [], "imgs": []}
with sync_playwright() as p:
    b = p.chromium.launch(**({"executable_path": os.environ["CHROME"]} if os.environ.get("CHROME") else {}))

    def ctx_for(w, scheme="light"):
        mobile = w < 768
        c = b.new_context(viewport={"width": w, "height": 820}, is_mobile=mobile, has_touch=mobile, color_scheme=scheme)
        c.add_init_script(f"localStorage.setItem('butiki-theme','{scheme}')")
        pg = c.new_page()
        pg.on("console", lambda m: R["console"].append(f"[{w}/{scheme}] {m.type}: {m.text[:160]}") if m.type in ("error", "warning") else None)
        pg.on("pageerror", lambda e: R["console"].append(f"pageerror {e}"))
        return c, pg

    def go(pg, r):
        path, _, tpl = r.partition("@")
        pg.goto(BASE + path); pg.wait_for_timeout(250)
        if path.startswith("#/boutique"):
            if tpl == "en":
                pg.evaluate("window.__butiki && window.__butiki.setProto({country: 'UG', template: 'general'})")
            else:
                pg.evaluate(f"window.__butiki && window.__butiki.setProto({{country: 'CI', template: '{tpl or 'mode'}'}})")
            # fait apparaître les sections révélées au défilement
            pg.evaluate("window.scrollTo(0, document.body.scrollHeight)"); pg.wait_for_timeout(150)
            pg.evaluate("window.scrollTo(0, 0)")
        else:
            pg.evaluate(f"window.__butiki && window.__butiki.setProto({{country: '{'UG' if tpl == 'en' else 'CI'}'}})")
        pg.wait_for_timeout(250)
        # Le site public a une seule animation d'ouverture (1,6 s) : on attend qu'elle soit finie.
        if path in ("#/site", "#/site/tarifs", "#/site/aide"): pg.wait_for_timeout(1500)

    for w in WIDTHS:
        c, pg = ctx_for(w)
        for r in ROUTES:
            go(pg, r)
            ov = pg.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth")
            if ov > 0: R["overflow"].append((w, r, ov))
            if w == 1440:
                R["titles"][r] = pg.title()
                t = pg.evaluate(TYPO_JS)
                if t: R["typo"][r] = t
                bad = pg.evaluate("[...document.images].filter(i => i.complete && i.naturalWidth === 0).map(i => i.src)")
                if bad: R["imgs"].append((r, bad))
            if w in (320, 390):
                t = pg.evaluate(TARGETS_JS)
                if t: R["targets"].append((w, r, t[:6]))
        c.close()

    for scheme in ("light", "dark"):
        for w in (390, 1440):
            c, pg = ctx_for(w, scheme)
            for r in ROUTES:
                go(pg, r)
                pg.add_script_tag(content=AXE)
                v = pg.evaluate("async () => (await axe.run(document, {runOnly: ['wcag2a','wcag2aa','wcag21aa','wcag22aa','best-practice']})).violations.map(v => v.id + ' x' + v.nodes.length + ' ' + v.nodes.slice(0,2).map(n => n.target.join(' ')).join(' | '))")
                if v: R["axe"].append((scheme, w, r, v))
                if w == 1440:
                    os.makedirs("tools/qa/out", exist_ok=True); pg.screenshot(path=f"tools/qa/out/{scheme}-{r.replace('#/','').replace('/','_').replace('?','_').replace('@','_') or 'accueil'}.png")
            c.close()
    b.close()

os.makedirs("tools/qa/out", exist_ok=True)
json.dump(R, open("tools/qa/out/audit.json", "w"), indent=1, ensure_ascii=False)
for k, v in R.items():
    if k != "titles": print(k, len(v))
