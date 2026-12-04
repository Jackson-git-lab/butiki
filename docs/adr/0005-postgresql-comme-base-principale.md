# ADR 0005 : PostgreSQL comme base principale

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.5

## Contexte

Commandes, paiements, stock et comptes demandent des transactions ACID. Le volume cible (quelques To) reste à la portée d'une base relationnelle.

## Décision

PostgreSQL 16 auto-hébergé, une base par service. Les attributs libres des produits sont dans une colonne JSONB. Les tables de commandes et de paiements seront partitionnées par date ; le `shop_id` partout prépare un sharding (Citus) si la cible est dépassée.

## Compromis accepté

Le sharding devra être mis en place à la main au-delà de la cible.

## Alternative écartée

Une base NoSQL (Cassandra, DynamoDB, MongoDB) : aucun gain à cette échelle, perte des transactions et une technologie de plus.
