# ADR 0007 : RabbitMQ pour les événements entre services

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.5

## Contexte

Les appels lents (SMS, e-mail, prestataires) ne doivent jamais bloquer une requête. Les services s'informent mutuellement (`CommandeCréée`, `PaiementConfirmé`, `StockRéservé`…).

## Décision

RabbitMQ : un nœud avec files durables et messages persistants au lancement, cluster de trois nœuds avec files quorum en phase 2. Chaque file a sa file de rejeu (DLQ). Les schémas des événements sont versionnés dans `contracts/events/`.

## Compromis accepté

Pas de relecture de l'historique des messages, contrairement à Kafka : l'outbox PostgreSQL sert de source pour republier.

## Alternative écartée

Kafka, réservé au jour où il faudra traiter un flux d'événements de navigation à très haut débit.
