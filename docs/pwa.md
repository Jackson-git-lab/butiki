# Application installable et hors ligne

Le back-office et chaque vitrine s'installent sur l'écran d'accueil (Android, iOS, ordinateur) et gardent un hors-ligne volontairement limité à la **lecture**.

## Fonctionnement

| | Back-office | Vitrine |
|---|---|---|
| Manifeste | `apps/backoffice/public/manifest.webmanifest` (Butiki) | `/manifest`, un par boutique : nom, couleur, icônes tirés des données publiques, Butiki en repli (`lib/pwa.ts`) |
| Icônes | `public/icons` (192, 512, maskable), issues de `docs/brand/icons` | `/icone/192`, `/icone/512`, `/icone/maskable` : logo de la boutique sur sa couleur, ou son initiale |
| Service worker | `public/sw.js` | `public/sw.js` (un par nom d'hôte, donc par boutique) |

Les service workers sont écrits à la main (une centaine de lignes, sans Workbox). Ils ne sont enregistrés qu'en production. Les textes, la bannière « Installer l'application » (invite native, ou étapes du menu Partager sur Safari iOS) et l'avis « nouvelle version disponible » viennent de `packages/ui` (`pwa-prompts.tsx`) et de `common.pwa` dans `packages/i18n`. Un refus d'installer n'est pas reposé avant 30 jours. La mise à jour ne recharge jamais la page d'elle-même : la personne choisit « Actualiser ». La prise en main par le worker à la première visite ne recharge rien non plus ; le budget Lighthouse de la vitrine le vérifie (un seul document par visite).

## Hors ligne

Back-office :

- disponible : l'application elle-même, et les dernières réponses déjà chargées pour la boutique, les commandes et les produits (liste et détail), les catégories et le tableau de bord ;
- indisponible : toute écriture. Hors connexion, elle n'est pas envoyée et échoue comme une coupure réseau (`guardedFetch` dans `src/api.ts`) ; un bandeau l'explique. Rien n'est mis en file d'attente, donc aucun risque de commande ou de paiement en double ;
- les copies de données sont supprimées à la connexion, à la déconnexion et sur toute réponse 401 ou 403. Paiements, remboursements, factures, abonnement et authentification ne sont jamais gardés.

Vitrine :

- disponible : fichiers statiques, et accueil, produits, fiches produit, À propos et Contact déjà consultés (copie servie tout de suite, puis rafraîchie en arrière-plan). Une page jamais vue affiche `/hors-ligne` ;
- jamais gardé ni servi depuis une copie : panier, commande, paiement, suivi (liens secrets), appels d'API, requêtes avec identité (`Authorization`), réponses `private` ou `no-store`, résultats de recherche. Le contenu du panier reste dans le navigateur, hors du service worker ;
- les images hébergées sur un autre domaine ne sont pas gardées.

## Tester

- Tests : `pnpm --filter @butiki/backoffice test` et `pnpm --filter @butiki/vitrine test` (stratégies de cache, routes exclues, manifestes, composant d'installation). Les workers sont exécutés avec un faux `CacheStorage` (`packages/ui/src/lib/sw-test-harness.ts`).
- À la main : `pnpm build` puis `pnpm --filter @butiki/backoffice preview` (ou `pnpm --filter @butiki/vitrine start` avec une boutique sur `maboutique.localhost:3000`). Dans les DevTools de Chrome, onglet Application : Manifest (installabilité), Service Workers (cocher « Offline »), Cache Storage. Lighthouse : catégorie « Progressive Web App » ou audit « Installable ».
- Changer le comportement d'un worker : incrémenter `VERSION` en tête de `sw.js` ; les anciens caches sont supprimés à l'activation.
