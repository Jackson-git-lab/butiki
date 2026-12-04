# ADR 0009 : Authentification sans état : JWT RS256 et cookie HttpOnly

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.10

## Contexte

Les services doivent pouvoir être répliqués sans session partagée, et chacun doit vérifier l'identité sans appeler le service Identité.

## Décision

Identité émet un jeton d'accès JWT signé en RS256 (15 min, rôles et `shop_id`) et un jeton de rafraîchissement de 30 jours, renouvelé à chaque usage avec détection de réutilisation. Les clés publiques sont exposées en JWKS ; passerelle et services les vérifient localement. Les jetons sont dans des cookies `HttpOnly; Secure; SameSite=Lax`, jamais dans le localStorage ; le back-office ajoute un jeton CSRF. Autorisation RBAC (CUSTOMER, SHOP_OWNER, SHOP_STAFF, SUPPORT, ADMIN) avec `@PreAuthorize`.

## Compromis accepté

La révocation immédiate passe par une liste noire dans Valkey, consultée par la passerelle ; la durée de vie courte limite le reste.

## Alternative écartée

Des sessions côté serveur : révocation simple, mais un magasin de sessions partagé et un appel à chaque requête.
