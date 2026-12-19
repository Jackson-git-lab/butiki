# Tests de bout en bout

Playwright, dans `tests/e2e`, contre la pile de développement : services Java, vitrine Next.js, dépendances Docker et faux Jèko (aucun argent réel, aucune clé de prestataire).

| Scénario            | Vérifie                                                                      |
| ------------------- | ---------------------------------------------------------------------------- |
| `01-vitrine`        | boutique publiée avec 5 produits, fiche et ajout au panier                   |
| `02-commande-wave`  | commande par Wave jusqu'au faux Jèko, statut « payée », e-mail au commerçant |
| `03-webhook-double` | webhook envoyé deux fois : un seul passage à « payée », un seul e-mail       |

Chaque scénario crée son commerçant et sa boutique : on peut les rejouer sans remise à zéro.

## En local

```bash
tests/e2e/scripts/stack.sh up                  # construit si besoin, démarre et attend la pile
pnpm --filter @butiki/e2e exec playwright install chromium
pnpm --filter @butiki/e2e e2e
tests/e2e/scripts/stack.sh down                # --volumes pour effacer aussi les données
```

Les boutiques sont servies sur `<nom>.localhost:3000` ; `E2E_VITRINE_URL`, `E2E_API_URL`, `E2E_JEKO_URL` et `E2E_MAILPIT_URL` changent les adresses. Journaux de la pile : `tests/e2e/.stack/`.

La CI (`ci-e2e.yml`) fait la même chose et publie le rapport Playwright.
