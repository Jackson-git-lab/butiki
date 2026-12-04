# ADR 0004 : Multi-locataire par shop_id et Row-Level Security

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.4, B.8

## Contexte

La cible est de 50 000 boutiques. Une erreur de code ne doit jamais exposer les données d'une boutique à une autre.

## Décision

Une seule base par service, partagée par toutes les boutiques. Chaque ligne porte un `shop_id`, présent dans toutes les clés et tous les index. Le filtre est imposé deux fois : filtre Hibernate dans l'application et Row-Level Security dans PostgreSQL. Les API vérifient en plus l'appartenance de la ressource à la boutique du JWT.

## Compromis accepté

Exige de la rigueur : toute nouvelle table doit porter `shop_id` et sa politique RLS, ce que les tests d'intégration vérifient.

## Alternative écartée

Une base (ou un schéma) par boutique : isolation forte, mais ingérable à 50 000 boutiques (migrations, connexions, sauvegardes).
