# Test de charge

[k6](https://k6.io) (gratuit, open source), dans `tests/charge`, contre la pile locale de la recette. Objectif : **150 requêtes par seconde** sur le serveur unique de l'[ADR 0022](adr/0022-demarrer-sur-un-seul-serveur.md), avec p95 sous 500 ms en lecture et moins de 1 % d'erreurs.

## Lancer

Installer k6 ([doc](https://grafana.com/docs/k6/latest/set-up/install-k6/)), puis :

```bash
tests/charge/run.sh            # mix réaliste
tests/charge/run.sh navigation # ou panier, commande
```

Le script démarre la pile (`tests/e2e/scripts/stack.sh`), crée une boutique de test avec le seed de la recette (stock élevé, paiement Wave chez le faux Jèko), lance k6 et écrit `tests/charge/resultats/resume.md` et `resume.json`. `KEEP_STACK=1` laisse la pile allumée. Variables utiles : `TARGET_RPS` (150), `DURATION` (2m), `RAMP_UP` (30s), `SHARE_CART` (15) et `SHARE_ORDER` (5) pour le mix.

Les seuils se règlent aussi par l'environnement : `P95_READ_MS` (500), `P95_WRITE_MS` (1000), `MAX_ERROR_RATE` (0.01). Un seuil franchi fait échouer k6 (code de sortie 99), donc le script et le workflow.

En CI : workflow « Test de charge », lancé à la main uniquement (Actions, Run workflow).

## Ce que mesurent les scénarios

Chaque itération fait 3 requêtes ; k6 garde le débit visé constant (arrivées par seconde) et le monte en `RAMP_UP`.

| Scénario     | Requêtes                                                                    | Type      |
| ------------ | --------------------------------------------------------------------------- | --------- |
| `navigation` | accueil, liste de produits, fiche produit (pages de la vitrine)             | lecture   |
| `panier`     | enregistrement, relecture, validation du panier (API publique)              | panier    |
| `commande`   | panier, validation, création de la commande Wave (stock réservé, faux Jèko) | commande  |
| `mix`        | 80 % navigation, 15 % panier, 5 % commande                                  | les trois |

## Lire le résultat

- Le tableau donne les durées par type (moyenne, médiane, p90, p95, max) : le p95 de la lecture est le chiffre à comparer à l'objectif.
- « Itérations abandonnées » non nul : le serveur ne tient pas le débit visé (k6 n'a plus de VU libre), même si les seuils passent.
- Un taux d'erreurs élevé vient souvent d'un stock épuisé ou d'une limite de débit : regarder `tests/e2e/.stack/*.log`.

## Limites

- Une machine locale n'est pas le VPS de production : processeur, mémoire, disque et réseau diffèrent, et k6 tourne sur la même machine que la pile. Les chiffres comparent des versions entre elles ; ils ne garantissent pas la capacité du serveur.
- Le paiement passe par le faux Jèko : la latence du vrai prestataire n'est pas mesurée.
- Une seule boutique, 5 produits : le cache et la base sont plus favorables qu'en production.
- La limite de débit de la passerelle est relevée (le test part d'une seule IP) : elle n'est pas testée.
