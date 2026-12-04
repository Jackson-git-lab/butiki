# ADR 0002 : Back-office et administration en SPA React + Vite

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.3

## Contexte

Le back-office est utilisé après connexion, n'a pas besoin d'être référencé et doit être très interactif (catalogue, commandes, paramètres).

## Décision

Le back-office commerçant et l'administration sont des applications monopages React + Vite avec TanStack Query (cache des données serveur) et React Hook Form. Le code est découpé par route. L'administration n'est accessible que par le VPN WireGuard.

## Compromis accepté

Premier chargement plus lourd qu'une page rendue côté serveur, acceptable une fois le commerçant connecté. Les SPA sont des fichiers statiques servis par Caddy et le CDN, sans serveur supplémentaire.

## Alternative écartée

Next.js partout : un seul cadre, mais un serveur de rendu inutile pour des écrans non référencés.
