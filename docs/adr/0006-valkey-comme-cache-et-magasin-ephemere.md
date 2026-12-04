# ADR 0006 : Valkey comme cache et magasin éphémère

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.5, B.7

## Contexte

La lecture de catalogue domine ; les OTP ont une durée de vie ; la passerelle doit compter les requêtes pour limiter le débit.

## Décision

Valkey (fork open source de Redis, licence BSD), une instance avec persistance AOF au lancement : cache du catalogue et de la configuration des boutiques (cache-aside, invalidation par événement et TTL de 10 min), OTP hachés, compteurs de limitation de débit, liste des jetons révoqués, paniers d'invités. Accès par Spring Data Redis.

## Compromis accepté

Cohérence à terme entre le cache et la base, acceptable pour une vitrine. La perte de l'instance donne un cache froid, plus lent mais sans interruption.

## Alternative écartée

Memcached : pas de structures de données, de persistance ni de réplication. Redis : licence devenue non open source.
