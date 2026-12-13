# ADR 0010 : Démarrer sur deux VPS avec Docker Compose

- **Statut :** acceptée, précisée par l'[ADR 0022](0022-demarrer-sur-un-seul-serveur.md) : démarrage sur un seul serveur, cette architecture reste la cible
- **Date :** 2026-12-04

## Contexte

Le budget d'hébergement est de 20 000 FCFA par mois au lancement. L'infrastructure doit suivre les revenus.

## Décision

Phase 1 : deux VPS (principal et secondaire) reliés par WireGuard, conteneurs Docker Compose, Caddy en reverse proxy (TLS Let's Encrypt, domaines des commerçants). Le secondaire porte le réplica PostgreSQL et la supervision. Phase 2 : k3s sur 3 à 5 VPS ; phase 3 : Kubernetes sur plusieurs zones. Les mêmes fichiers Compose servent en développement, préproduction et production.

## Compromis accepté

Le serveur principal est un point de défaillance unique pour les commandes : objectif de 99,5 % au lieu de 99,9 %, atténué par le cache CDN (`stale-if-error`), la réplication et une reprise testée chaque trimestre (RPO ≤ 1 min, RTO ≤ 2 h).

## Alternative écartée

Kubernetes dès le départ : coût d'exploitation et de machines hors budget.
