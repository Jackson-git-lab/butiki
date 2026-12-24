# Guide d'administration

Ce guide est destiné à l'équipe de la plateforme Butiki (support et administrateurs). Il décrit l'application d'administration, les règles d'accès et les points d'API utiles. Les procédures d'exploitation sont dans [docs/exploitation](../exploitation/).

## Accès

L'administration n'est pas ouverte sur internet. Un accès passe par trois barrières :

1. **Réseau** : l'adresse doit figurer dans la liste `ADMIN_ALLOWED_IPS` de la passerelle (sinon la réponse est une 404). Voir [securite-reseau.md](../exploitation/securite-reseau.md).
2. **Rôle** : le compte porte le rôle plateforme `SUPPORT` ou `ADMIN`.
3. **Double validation** : le compte a activé le code TOTP, et la session est complète. Sans cela, le compte agit comme un acheteur ([ADR 0024](../adr/0024-validation-en-deux-etapes-totp-et-session-restreinte.md)).

La connexion se fait avec un code reçu par e-mail ou par SMS, puis le code de l’application d’authentification. Un compte de l’équipe qui ne l’a pas encore activée le fait à sa première connexion. La connexion avec Google n’est pas proposée ici.

Les actions sensibles redemandent un code si la dernière authentification date de plus de 10 minutes. Le détail est dans l'[ADR 0025](../adr/0025-socle-de-securite-de-l-administration.md).

## Rôles

| Rôle | Peut |
| --- | --- |
| `SUPPORT` | consulter les boutiques, les signaux de risque et les paiements |
| `ADMIN` | en plus, modérer une boutique, accorder une période d'abonnement manuelle, changer le rôle d'un compte |

Un administrateur ne change pas son propre rôle, et le dernier `ADMIN` ne peut pas être retiré. Chaque changement de rôle est écrit dans un journal que personne ne peut modifier ni supprimer.

## Écrans

L'application d'administration a deux pages :

- **Boutiques** (accueil) : recherche par nom, filtres par modération, statut de publication et pays. Ouvrir une boutique affiche sa fiche et permet la modération.
- **Signaux** : dossiers de risque, filtrés par statut (ouvert, faux positif, confirmé, clos) et par niveau. Un dossier se traite avec une note et une raison ; une retenue temporaire peut être prolongée dans une limite de 168 heures.

## Modération des boutiques

| Action | Depuis | Résultat |
| --- | --- | --- |
| Suspendre | Active | statut `SUSPENDED` |
| Bannir | Active ou suspendue | statut `BANNED` |
| Réactiver | Suspendue ou bannie | statut `ACTIVE` |

Chaque action enregistre un motif et l'auteur dans l'historique de modération. La modération est réservée au rôle `ADMIN`.

## Points d'API

Les écrans passent par la passerelle (préfixe `/api` en développement). Ces points sont aussi utiles au support :

| Route | Rôle requis | Usage |
| --- | --- | --- |
| `GET /admin/shops` | SUPPORT, ADMIN | liste et recherche des boutiques |
| `GET /admin/shops/{id}` | SUPPORT, ADMIN | fiche d'une boutique |
| `POST /admin/shops/{id}/moderation` | ADMIN | suspendre, bannir, réactiver |
| `POST /admin/shops/{shopId}/subscription/manual-period` | ADMIN | période d'abonnement payée hors ligne |
| `GET /admin/payments/summary` | SUPPORT, ADMIN | totaux des paiements |
| `GET /admin/payments/transactions` | SUPPORT, ADMIN | liste des transactions |
| `GET /admin/payments/shops/{shopId}/transactions/{id}` | SUPPORT, ADMIN | détail d'une transaction |
| `PUT /admin/accounts/{id}/platform-role` | ADMIN | changer le rôle plateforme d'un compte |

## Exploitation

- Déploiement, retour arrière : [deploiement.md](../exploitation/deploiement.md)
- Sauvegardes et reprise : [sauvegardes.md](../exploitation/sauvegardes.md), [reprise-apres-sinistre.md](../exploitation/reprise-apres-sinistre.md)
- Supervision : [supervision.md](../exploitation/supervision.md)
- Clés et secrets : ne jamais les mettre dans le dépôt. En production, ils sont chiffrés avec SOPS et age ([prestataires.md](../prestataires.md)).
