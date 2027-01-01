# ADR 0025 : Socle de sécurité de l'administration de la plateforme

- **Statut :** acceptée.
- **Date :** 2026-12-20

## Contexte

L'équipe Butiki (rôles `SUPPORT` et `ADMIN`) peut agir sur toutes les boutiques : son accès est le plus dangereux de la plateforme. Il doit rester inutilisable avec un seul facteur volé, hors du réseau d'administration, et laisser une trace de chaque changement de droits.

## Décision

1. **Deux barrières à la passerelle**, avant tout service. `ADMIN_ALLOWED_IPS` (adresses ou plages CIDR, IPv4 ou IPv6) filtre `/admin/**` et `/api/admin/**` avant la lecture du jeton : hors liste, 404, comme le snippet `sans_plateforme` du Caddy ; liste vide, tout est refusé. Ensuite le jeton, déjà vérifié par le filtre existant, doit porter `SUPPORT` ou `ADMIN` et `mfa` dans `amr`.
2. **Le service refait le contrôle** : `@platformAccess.admin()` (module `security`) exige le rôle et `mfa`. La passerelle n'est qu'une première barrière.
3. **Identité n'émet les rôles de plateforme qu'à une session complète** : sans `mfa` dans `amr` (ou en session restreinte), le jeton est celui d'un acheteur. Un compte de l'équipe doit donc activer le TOTP (ADR 0024) avant de pouvoir agir. Ces jetons vivent 5 minutes (`butiki.jwt.platform-access-token-ttl`) au lieu de 15.
4. **`@RecentAuth`** (module `security`) refuse d'appeler un contrôleur si `auth_time` a plus de 10 minutes (réglable par annotation) : 403 `auth.reauthentication-required`, comme pour payments, que le front résout en redemandant le code (`/auth/2fa/verify`).
5. **`PUT /admin/accounts/{id}/platform-role`** : ADMIN seulement, authentification récente, jamais sur son propre compte (403 `admin.self-change`), jamais en retirant le dernier ADMIN (409 `admin.last-admin`, décidé sous verrou des lignes ADMIN pour que deux retraits simultanés n'en suppriment pas deux). Chaque changement écrit une ligne dans `identity.platform_role_changes` (V7) : qui, quel compte, ancien et nouveau rôle, empreinte HMAC de l'adresse, date, et le motif, obligatoire (V13). Un déclencheur refuse toute modification et toute suppression, sans exception de purge ; aucune clé étrangère, pour que le journal survive à un compte supprimé.

## Conséquences

- Un rôle retiré court encore jusqu'à 5 minutes dans les jetons déjà émis ; la garde du dernier ADMIN se fait en base, pas sur le jeton de l'appelant.
- Un compte `ADMIN` qui désactive son TOTP perd ses droits au renouvellement suivant : c'est voulu.
- Le premier `ADMIN` d'une installation est posé en base ; les rôles suivants passent par cette route.
- `ADMIN_ALLOWED_IPS` est lu par le Caddy et par la passerelle ; il doit rester le même des deux côtés (`infra/prod/compose.yaml`).
