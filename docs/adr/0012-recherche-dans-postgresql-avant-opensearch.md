# ADR 0012 : Recherche dans PostgreSQL avant OpenSearch

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.5

## Contexte

Au lancement, environ 100 000 produits. Un moteur dédié demande à lui seul 2 à 4 Go de mémoire sur un serveur qui en a 16.

## Décision

La recherche s'appuie sur PostgreSQL (`tsvector`, `unaccent`, `pg_trgm` pour les fautes de frappe). OpenSearch prend le relais quand le volume l'exige, alimenté par les événements du catalogue.

## Compromis accepté

Une recherche moins riche au départ (pertinence, synonymes).

## Alternative écartée

OpenSearch ou Elasticsearch dès le lancement.
