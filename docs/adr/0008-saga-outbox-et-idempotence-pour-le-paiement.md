# ADR 0008 : Saga, outbox et idempotence pour le paiement

- **Statut :** acceptée, précisée par l'[ADR 0021](0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md) pour Wave : référence unique au lieu de la clé d'idempotence, compensation à l'expiration seulement.
- **Date :** 2026-12-04

## Contexte

Le paiement traverse internet, dépend de prestataires externes et manipule de l'argent. Une transaction distribuée en deux phases serait bloquante et son coordinateur serait un point de défaillance unique.

## Décision

Le paiement est une saga de transactions locales : Commandes crée la commande `EN_ATTENTE_PAIEMENT` et écrit `CommandeCréée` dans sa table outbox dans la même transaction ; Catalogue réserve le stock 15 min ; Paiements crée la session chez le prestataire avec une clé d'idempotence égale à l'identifiant de commande ; le webhook est vérifié (signature puis interrogation de l'API) et enregistré une seule fois. En cas d'échec ou d'expiration, une compensation libère le stock et annule la commande. Un rapprochement quotidien compare le journal aux relevés. Appels protégés par Resilience4j (timeout 5 s, retries avec backoff et jitter, circuit breaker).

## Compromis accepté

Des états intermédiaires visibles (« en attente de paiement ») et plus de code que pour une transaction unique.

## Alternative écartée

Le commit en deux phases (2PC).
