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
| `SUPPORT` | consulter les boutiques, les commandes, les signaux de risque, les paiements et les offres, sans rien modifier |
| `ADMIN` | en plus, modérer une boutique, traiter les signalements et retirer un produit, annoter et décider les dossiers de risque, vérifier les transferts, accorder une période d'abonnement manuelle, annoncer un prix et proposer ou retirer une offre, changer le rôle d'un compte |

Un administrateur ne change pas son propre rôle, et le dernier `ADMIN` ne peut pas être retiré. Chaque changement de rôle demande un motif et est écrit dans un journal que personne ne peut modifier ni supprimer.

## Écrans

L'application d'administration a ces pages :

- **Accueil** : le tableau de bord (voir plus bas), puis les boutiques : recherche par nom, filtres par modération, statut de publication et pays. Ouvrir une boutique affiche sa fiche, les contacts qu'elle publie si elle est en ligne et, à la demande, ses dernières commandes. La modération est proposée aux administrateurs.
- **Modération** : signalements à traiter, classés ou fondés ; voir plus bas.
- **Rechercher** : une commande, par le téléphone complet du client ou par l'adresse de la boutique et le numéro de commande.
- **Paiements** : ce qui attend l'équipe, les paiements, les reversements et les remboursements, en lecture.
- **Signaux** : dossiers de risque, filtrés par statut (ouvert, faux positif, confirmé, clos) et par niveau. Un dossier se traite avec une note et une raison ; une retenue temporaire peut être prolongée dans une limite de 168 heures.
- **Offres** : toutes les offres avec leurs plafonds, leurs fonctions, leurs prix en vigueur et à venir, et la durée de l'essai.
- **Journal** et **Équipe** (administrateurs) : voir plus bas.

## Tableau de bord

- « À traiter » compte les noms de vendeur à confirmer, les signalements, les dossiers de risque ouverts, les transferts bloqués ou sans résultat, les montants divergents, les paiements ni reversés ni remboursés et les écarts de relevés.
- Les montants restent dans leur devise : rien n'est additionné d'une devise à l'autre. Le volume compte les commandes payées, ni annulées ni remboursées.
- Les chiffres de Commerce sont calculés au plus toutes les 5 minutes. Un service en panne est signalé et ses chiffres manquent.
- Aucun taux de conversion : les visites ne sont pas mesurées.

## Journal

Le journal réunit par date ce que chaque service garde : modération, fermetures et vérifications des boutiques, signalements, offres, périodes payées hors ligne, consultations de commandes, dossiers de risque, transferts, rôles de l'équipe et recherches de comptes. Il n'y a pas de table centrale : chaque ligne est écrite dans la transaction de son action. Si un service ne répond pas, la page le dit et le journal est incomplet. Les auteurs et les cibles sont des identifiants internes.

## Équipe

- Un compte se cherche par son adresse e-mail complète, jamais par un début d'adresse. Chaque recherche est journalisée (empreinte de l'adresse seulement), trouvée ou non, et limitée à 20 par heure et par administrateur.
- La personne doit déjà avoir un compte. Le rôle n'agit qu'une fois la validation en deux étapes activée, et le changement prend effet en 5 minutes au plus.
- Un compte qui n'a qu'un numéro de téléphone ne se cherche pas ici : la personne ajoute d'abord une adresse e-mail à son compte.

## Offres et tarifs

- Un prix ne se modifie pas et ne se supprime pas. Un nouveau prix s'annonce 30 jours au moins à l'avance (un an au plus) ; seul le premier prix d'une offre dans une devise peut s'appliquer tout de suite. Une erreur se corrige par un autre prix, annoncé avec le même préavis.
- Le commerçant voit le prix à venir dans son abonnement. Aucun message ne lui est envoyé. Une échéance déjà ouverte garde son prix.
- Une offre sans prix en vigueur ne peut pas être proposée, et l'offre appliquée à l'ouverture des boutiques reste proposée. Retirer une offre ne change pas les abonnements existants.
- Les fonctions incluses, les plafonds et la durée de l'essai sont en lecture seule : ils dépendent du code et de la configuration.
- Chaque changement demande un motif et est écrit dans `subscriptions.plan_changes`, que personne ne peut modifier ni supprimer depuis l'application.

## Vue support

La vue support sert à répondre à un client ou à un commerçant. Elle ne permet aucune écriture ni action sur l'argent.

- La recherche par téléphone demande le numéro complet ; elle couvre toutes les boutiques. Elle rend au plus 50 commandes des 90 derniers jours.
- Le détail montre les statuts, les articles, les montants, la commune et le nom. Le téléphone est masqué ; le quartier et le repère ne sont pas montrés.
- Chaque recherche et chaque lecture est écrite dans `orders.support_access_log`, que personne ne peut modifier ni supprimer depuis l'application. La recherche y figure sous forme d'empreinte, jamais le numéro.

## Modération des boutiques

| Action | Depuis | Résultat |
| --- | --- | --- |
| Suspendre | Active | statut `SUSPENDED` |
| Bannir | Active ou suspendue | statut `BANNED` |
| Réactiver | Suspendue ou bannie | statut `ACTIVE` |

Chaque action enregistre un motif et l'auteur dans l'historique de modération. La modération est réservée au rôle `ADMIN`.

## Signalements et produits retirés

Un signalement vient d'un client (lien « Signaler » de la vitrine) ou de la détection de mots à la mise en vente d'un produit. Il ne retire rien à lui seul, et la détection ne bloque pas la vente : vérifier la fiche avant de décider.

- **Classer sans suite** : rien ne change. Un même mot n'est plus signalé pour ce produit.
- **Retirer le produit** : il repasse en brouillon et le commerçant ne peut plus le remettre en vente. Il voit le motif : l'écrire sans donnée personnelle. Les commandes déjà passées restent à honorer. Les autres signalements ouverts du produit sont clos avec lui.
- **Signalement d'une boutique** : le retenir ne change rien à la boutique ; la modération se fait depuis sa fiche.
- **Rétablir** : depuis un signalement fondé. Le produit reste en brouillon.
- **Effacer le commentaire** : pour une demande d'effacement reçue par e-mail.

Les mots surveillés sont dans `contracts/prohibited-products.json` (mots, catégorie, pays), à valider par un juriste avant l'ouverture. Les modifier demande un déploiement de Commerce.

## Points d'API

Les écrans passent par la passerelle (préfixe `/api` en développement). Ces points sont aussi utiles au support :

| Route | Rôle requis | Usage |
| --- | --- | --- |
| `GET /admin/shops` | SUPPORT, ADMIN | liste et recherche des boutiques |
| `GET /admin/shops/{id}` | SUPPORT, ADMIN | fiche d'une boutique |
| `POST /admin/orders/search` | SUPPORT, ADMIN | recherche de commandes (le numéro reste hors de l'adresse) |
| `GET /admin/orders/{shopId}/{orderId}` | SUPPORT, ADMIN | détail d'une commande, téléphone masqué |
| `GET /admin/reports` | SUPPORT, ADMIN | signalements par statut |
| `POST /admin/reports/{id}/decision` | ADMIN | classer ou retenir un signalement |
| `POST /admin/reports/{id}/erasure` | ADMIN | effacer le commentaire et l'empreinte |
| `POST /admin/reports/products/{shopId}/{productId}/restore` | ADMIN | rétablir un produit retiré |
| `POST /admin/shops/{id}/moderation` | ADMIN | suspendre, bannir, réactiver |
| `POST /admin/shops/{shopId}/subscription/manual-period` | ADMIN | période d'abonnement payée hors ligne |
| `GET /admin/plans` | SUPPORT, ADMIN | offres, prix et durée de l'essai |
| `POST /admin/plans/{code}/prices` | ADMIN | annoncer un prix |
| `PUT /admin/plans/{code}/availability` | ADMIN | proposer ou retirer une offre |
| `GET /admin/payments/summary` | SUPPORT, ADMIN | totaux des paiements |
| `GET /admin/payments/transactions` | SUPPORT, ADMIN | liste des transactions |
| `GET /admin/payments/shops/{shopId}/transactions/{id}` | SUPPORT, ADMIN | détail d'une transaction |
| `PUT /admin/accounts/{id}/platform-role` | ADMIN | changer le rôle plateforme d'un compte |
| `POST /admin/accounts/search` | ADMIN | compte d'une adresse e-mail exacte (elle reste hors de l'adresse) |
| `GET /admin/overview` | SUPPORT, ADMIN | chiffres de Commerce pour le tableau de bord |
| `GET /admin/audit`, `/admin/payments/audit`, `/admin/accounts/audit` | ADMIN | journal de chaque service |

## Exploitation

- Déploiement, retour arrière : [deploiement.md](../exploitation/deploiement.md)
- Sauvegardes et reprise : [sauvegardes.md](../exploitation/sauvegardes.md), [reprise-apres-sinistre.md](../exploitation/reprise-apres-sinistre.md)
- Supervision : [supervision.md](../exploitation/supervision.md)
- Clés et secrets : ne jamais les mettre dans le dépôt. En production, ils sont chiffrés avec SOPS et age ([prestataires.md](../prestataires.md)).
