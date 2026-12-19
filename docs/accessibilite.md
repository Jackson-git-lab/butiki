# Audit d'accessibilité des fronts

`tools/qa/audit.py` parcourt les pages de la vitrine, du back-office, de la console d'administration et du site public avec Chromium (Playwright), et échoue à la moindre violation. Il tourne en CI sur chaque pull request qui touche `apps/` ou `packages/` (job « Accessibilité » de `ci-frontend.yml`).

## Ce qui est vérifié

Pour chaque page, aux largeurs 320, 390, 768, 1 024 et 1 440 px :

- axe-core : WCAG 2.0, 2.1 et 2.2 niveaux A et AA, plus les bonnes pratiques ;
- aucun débordement horizontal ;
- cibles tactiles d'au moins 24 px (WCAG 2.2, critère 2.5.8) ; celles de moins de 44 px sont seulement listées (`targets_comfort`) ;
- aucune erreur ni avertissement dans la console, aucune réponse 5xx, aucune image cassée.

Le site public est aussi audité en thème sombre, seul front qui en propose un.

## Ce qui est couvert

| Front | Pages | Données |
| --- | --- | --- |
| Vitrine | accueil, produits, fiche produit, panier, commande, à propos, contact, suivi inconnu, page introuvable | API de démonstration `apps/vitrine/perf` |
| Back-office | connexion, inscription, assistant de boutique, lien de renouvellement, tableau de bord, commandes, bon de livraison, produits, apparence, livraison, paiements, offres, réglages, page introuvable | appels à l'API simulés dans le navigateur (`fake_api`) |
| Administration | liste des boutiques | idem |
| Site public | accueil, tarifs, exemples, aide, un article, textes légaux, en français et en anglais | pages statiques |

Les états qui dépendent d'une vraie pile (paiement en cours chez le prestataire, retour de Wave, listes longues) ne sont pas parcourus : seuls les écrans atteignables avec le jeu de données minimal de `audit.py` le sont. Ajouter une page : l'inscrire dans `TARGETS`, et ses données dans `DATA` si elle appelle l'API.

## Lancer en local

```sh
pnpm install
NEXT_PUBLIC_ROOT_DOMAIN=localhost API_URL=http://127.0.0.1:8099 pnpm build
node apps/vitrine/perf/demo-api.mjs 8099 &
(cd apps/vitrine && pnpm start &)
(cd apps/backoffice && pnpm exec vite preview --port 4174 &)
(cd apps/admin && pnpm exec vite preview --port 4175 &)
python3 -m http.server 3002 -d apps/landing/out &
pip install playwright && playwright install chromium
python3 tools/qa/audit.py            # --only backoffice,landing et --widths 320,1440 pour aller plus vite
```

Le détail est écrit dans `tools/qa/out/audit.json` ; `BUTIKI_SHOTS=1` ajoute des captures. Les adresses se changent avec `BUTIKI_VITRINE_URL`, `BUTIKI_BACKOFFICE_URL`, `BUTIKI_ADMIN_URL` et `BUTIKI_LANDING_URL`.
