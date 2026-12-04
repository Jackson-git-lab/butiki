# ADR 0001 : Vitrine rendue côté serveur avec Next.js, derrière un CDN

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.3, B.7

## Contexte

95 % du trafic est de la lecture de vitrine, sur des smartphones d'entrée de gamme et un réseau 3G lent. La vitrine doit s'afficher en moins de 3 s, avec moins de 150 Ko de JavaScript compressé au chargement initial, et les boutiques doivent être référencées.

## Décision

La vitrine est une application React 19 rendue côté serveur par Next.js (SSR et génération statique incrémentale, régénération toutes les 60 s ou à la modification du catalogue). Le HTML produit est mis en cache par le CDN Cloudflare. La vitrine est une PWA : un service worker garde le squelette et les produits déjà consultés.

## Compromis accepté

Un serveur Node.js de rendu en plus. Il reste léger et sans état ; son travail est surtout d'agréger des appels d'API. Une page peut afficher un prix vieux de quelques secondes : le prix est toujours revérifié au paiement.

## Alternative écartée

Une SPA pure, plus simple à déployer, mais qui oblige à télécharger tout le JavaScript avant le premier affichage.
