# ADR 0011 : Logiciels open source et offres gratuites remplaçables

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.1, B.11

## Contexte

Pas de budget pour des licences ni des services gérés, et pas de dépendance forte à un fournisseur.

## Décision

Uniquement des logiciels open source (PostgreSQL, Valkey, RabbitMQ, Garage, Caddy, Prometheus, Grafana, Loki…). Deux offres gratuites non open source sont acceptées parce qu'elles sont remplaçables : Cloudflare (Caddy sert sans lui) et l'hébergement du code sur GitHub (dépôt dupliqué possible sur Forgejo).

## Compromis accepté

L'exploitation, les mises à jour et les sauvegardes sont à notre charge : elles sont automatisées (Ansible, mises à jour de sécurité automatiques).

## Alternative écartée

Des services gérés (base, file, stockage) : plus simples, mais hors budget et source de dépendance.
