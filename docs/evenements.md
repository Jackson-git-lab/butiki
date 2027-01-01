# Événements et contrats

Les services ne partagent aucune bibliothèque métier, seulement leurs contrats :

- **API REST** : chaque service publie son document OpenAPI sur `/v3/api-docs` et une interface Swagger sur `/swagger-ui.html` (ex. http://localhost:8081/swagger-ui.html pour identity).
- **Événements** : schémas JSON dans [`contracts/events`](../contracts/events).

## Format des messages

Chaque message suit l'[enveloppe commune](../contracts/events/envelope.json) ; `data` est décrit par le schéma `<type>.v<version>.json`.

```json
{
  "id": "01938a6e-7c1a-7b3e-9d2f-5a4c3b2a1f00",
  "type": "commerce.stock.reserved",
  "version": 1,
  "occurredAt": "2026-12-04T10:15:00Z",
  "shopId": "01938a6e-0000-7000-8000-000000000001",
  "correlationId": "4f1c2b7e9a",
  "data": { "orderId": "01938a6e-7c19-7000-8000-00000000abcd", "expiresAt": "2026-12-04T10:30:00Z" }
}
```

| Type                                     | Producteur             | Consommateurs                                                                                              |
| ---------------------------------------- | ---------------------- | ---------------------------------------------------------------------------------------------------------- |
| `commerce.product.changed`               | commerce (catalogue)   | cache de la vitrine, recherche                                                                             |
| `commerce.order.created`                 | commerce (commandes)   | notifications (file `notifications.order-created`)                                                         |
| `commerce.order.awaiting-payment`        | commerce (commandes)   | payments (file `payments.order-awaiting-payment`)                                                          |
| `commerce.stock.reserved`                | commerce (catalogue)   | aucun ; remplacé pour Paiements par `commerce.order.awaiting-payment`                                      |
| `commerce.stock.insufficient`            | commerce (catalogue)   | commerce (commandes) ; pas émis tant que la réservation est synchrone                                      |
| `payments.payment.confirmed`             | payments               | commerce (commandes, file `commerce.payment-results` ; abonnements, file `commerce.subscription-payments`) |
| `payments.payment.failed`                | payments               | commerce (commandes, file `commerce.payment-results` ; abonnements, file `commerce.subscription-payments`) |
| `commerce.order.paid`                    | commerce (commandes)   | notifications, payments (file `payments.order-paid`)                                                       |
| `commerce.order.preparing`               | commerce (commandes)   | notifications                                                                                              |
| `commerce.order.shipped`                 | commerce (commandes)   | notifications                                                                                              |
| `commerce.order.delivered`               | commerce (commandes)   | notifications                                                                                              |
| `commerce.order.cancelled`               | commerce (commandes)   | notifications, payments (file `payments.order-cancelled`)                                                  |
| `commerce.order.payment-declined`        | commerce (commandes)   | payments (file `payments.order-payment-declined`)                                                          |
| `commerce.order.refunded`                | commerce (commandes)   | payments (file `payments.order-refunded`)                                                                  |
| `payments.refund.completed`              | payments               | notifications (file `notifications.refunds`)                                                               |
| `payments.refund.blocked`                | payments               | notifications (file `notifications.refunds`)                                                               |
| `payments.account.changed`               | payments               | commerce (commandes, file `commerce.account-status` ; boutiques, file `commerce.account-identity`)         |
| `commerce.shop.payment-ready`            | commerce (commandes)   | notifications (file `notifications.payment-ready`)                                                         |
| `payments.payout.completed`              | payments               | notifications (file `notifications.payouts`)                                                               |
| `payments.payout.blocked`                | payments               | notifications (file `notifications.payouts`)                                                               |
| `payments.risk.flagged`                  | payments               | notifications (file `notifications.risk`)                                                                  |
| `commerce.subscription.awaiting-payment` | commerce (abonnements) | payments (file `payments.subscription-awaiting-payment`)                                                   |
| `commerce.subscription.changed`          | commerce (abonnements) | notifications (file `notifications.subscriptions`)                                                         |
| `commerce.subscription.invoice-issued`   | commerce (abonnements) | notifications (file `notifications.subscriptions`)                                                         |
| `commerce.customer.erased`               | commerce (commandes)   | notifications (file `notifications.customer-erased`)                                                       |
| `identity.account.erasure-requested`     | identity               | commerce (file `commerce.account-erasure`)                                                                 |
| `commerce.account.erasure-processed`     | commerce               | identity (file `identity.erasure-results`)                                                                 |
| `commerce.shop.moderated`                | commerce (boutiques)   | aucun pour l'instant (journal et audit)                                                                    |
| `commerce.shop.closed`                   | commerce (boutiques)   | payments (file `payments.shop-closed`), identity (file `identity.shop-closed`)                             |
| `commerce.shop.reopened`                 | commerce (boutiques)   | payments (file `payments.shop-closed`)                                                                     |
| `commerce.shop.purge-announced`          | commerce (boutiques)   | notifications (file `notifications.shop-purge`)                                                            |
| `commerce.shop.domain-failing`           | commerce (boutiques)   | notifications (file `notifications.shop-domain`)                                                           |
| `payments.account.closed`                | payments               | commerce (boutiques, file `commerce.account-closed`), notifications (file `notifications.shop-closed`)     |

`payments.payment.confirmed` porte le prix (`amount`), le montant payé (`grossAmount`) et `late` quand le paiement est constaté après la réservation. `payments.payment.failed` informe d'un essai échoué ou expiré, avec `retryable` : la commande n'est pas annulée pour autant. Le remboursement reste à faire ([ADR 0021](adr/0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md)).

À la confirmation, Commerce passe la commande `PAID`, sort le stock réservé et publie `commerce.order.paid`. Commande déjà annulée à l'expiration de sa réservation : il reprend le stock et la paie ; stock manquant, commande annulée pour une autre raison ou déjà payée par un autre paiement : il publie `commerce.order.payment-declined` (`paymentId`, prix, motif). Un échec ne change rien à la commande. Paiements retient les commandes annulées : plus de lien de paiement ni de nouvel essai.

`commerce.order.paid` déclenche le reversement du prix au commerçant, pour les seules commandes payées en ligne, sur le paiement désigné par `paymentId` (sans lui, le premier essai réussi ; un paiement inconnu part en file morte). `payments.payout.completed` l'annonce fait ; `payments.payout.blocked` porte la cause (`reason`) qui attend une action du commerçant ; `REVIEW_REQUIRED` (sort du transfert incertain) attend l'équipe et ne peut pas être relancé. Quand l'équipe constate que ce transfert n'est jamais parti, `payments.payout.blocked` est publié de nouveau avec `TRANSFER_REFUSED` : le commerçant peut relancer ([ADR 0026](adr/0026-deblocage-verifie-des-transferts-incertains.md)).

`commerce.order.payment-declined` fait rembourser le payeur depuis le magasin de la boutique, du prix payé seulement (les frais d'encaissement ne sont pas rendus). `commerce.order.refunded` porte le mode demandé par le commerçant : `TRANSFER_FROM_STORE` (Paiements annule le reversement s'il n'est pas parti, `PENDING`, `HOLD` ou `BLOCKED`, puis transfère le prix au numéro du payeur) ou `DECLARED_BY_MERCHANT` (le commerçant a déjà remboursé ; `amount` et `declaredOn` sont enregistrés, rien ne bouge). Un reversement déjà parti ou incertain n'est jamais annulé : le remboursement est alors `BLOCKED` (`PAYOUT_ALREADY_SENT`) et le commerçant rembourse lui-même puis le déclare : la déclaration remplace un transfert bloqué dont rien n'est parti, et le reversement annulé pour ce transfert est rouvert, au prix entier. Une déclaration faite alors que le transfert est en cours, parti ou incertain est ignorée, avec une ligne d'erreur. Un remboursement demandé par le commerçant et bloqué faute de numéro ou par un reversement parti ne retient pas le reversement. Un paiement refusé qui porte le reversement part en file morte. Un paiement a au plus un remboursement ; un prix ou une devise différents de ceux du paiement partent en file morte.`payments.refund.completed` annonce le prix rendu au payeur (sans frais d'encaissement) et `payments.refund.blocked` porte la cause (`reason`) ; Notifications ne prévient le commerçant que pour `PAYOUT_ALREADY_SENT` (rembourser lui-même puis déclarer), jamais pour une déclaration. Un remboursement demandé par le commerçant et bloqué faute de numéro ou par un reversement parti ne retient pas le reversement. Un paiement refusé qui porte le reversement part en file morte. Un paiement a au plus un remboursement ; un prix ou une devise différents de ceux du paiement partent en file morte.

`commerce.customer.erased` est publié quand un commerçant efface un client : `shopCustomerId` et `orderIds` (500 au plus par événement), sans contact. Notifications retrouve le numéro dans `order_contacts`, annule les messages au client pas encore partis vers lui dans cette boutique, puis remplace le numéro par `+99900000000`. La ligne reste jusqu'à sa purge : un événement en retard sur ces commandes (commande, statut, remboursement) est accusé sans message et ne recrée pas le contact. La file doit exister avant le premier envoi : déployer Notifications avant Commerce, sinon le message est perdu.

**Suppression d'un compte.** Identité la pilote ([ADR 0028](adr/0028-donnees-personnelles-export-suppression-conservation.md)). Passé le délai d'annulation, elle publie `identity.account.erasure-requested` (`requestId`, `accountId`, aucun contact). Commerce lit les contacts vérifiés et les boutiques possédées par `GET /internal/privacy/requests/{requestId}/subject` (secret entre services, ouvert seulement pendant l'exécution, jamais routé par la passerelle), efface boutique par boutique, puis répond par `commerce.account.erasure-processed` : `DONE`, `WAITING` (commande en cours : Identité ferme les sessions et bloque la connexion) ou `REFUSED` (boutique ouverte ou pas encore effacée : le compte reste utilisable), avec des codes de motif et `bannedMerchant`. Sans `DONE`, Identité republie chaque jour avec un nouvel `id` ; Commerce ne garde aucun état. Sur `DONE`, Identité supprime le compte.

**Invitations à la fermeture d'une boutique.** Sur `commerce.shop.closed`, Identité annule les invitations d'employés en attente créées avant `closedAt` : elles ne peuvent plus être acceptées, même après une réouverture. Rejouable. La file `identity.shop-closed` doit exister avant la fermeture, sinon le message est perdu pour Identité ; elle se coupe avec `butiki.identity.consumers.enabled=false`.

Un événement de compte ne concerne aucune boutique : `shopId` reste obligatoire dans l'enveloppe et porte l'UUID nul (`00000000-0000-0000-0000-000000000000`).

Les files `commerce.account-erasure` et `identity.erasure-results` doivent exister avant le premier envoi : déployer Commerce et Identité avant d'activer la suppression (`ACCOUNT_DELETION_ENABLED`). Leurs consommateurs se coupent avec `butiki.shop.consumers.enabled=false` et `butiki.identity.consumers.enabled=false`.

`commerce.shop.moderated` est publié à chaque décision de l'équipe sur une boutique (suspension, bannissement, levée), depuis la table `shop.outbox_events`. `data` porte `action` (`SUSPEND`, `BAN`, `REACTIVATE`), `moderationStatus` et `previousStatus` (`ACTIVE`, `SUSPENDED`, `BANNED`), `shopSlug`, `shopCountry`, `moderatedBy` (identifiant interne du compte de l'équipe) et `moderatedAt`. Le motif n'y figure pas : il reste dans le journal `shop.moderation_log`, qui est en ajout seul.

`commerce.shop.closed` ferme le compte de paiement de la boutique. Paiements n'efface rien tant qu'un paiement de commande est ouvert, qu'un paiement encaissé n'est ni reversé ni remboursé, ou qu'un reversement ou un remboursement est en cours ou bloqué : les reversements retenus le restent, et la tâche revient toutes les 10 minutes. Un remboursement bloqué dont rien n'est parti ne retient pas la fermeture quand le prix de ce même paiement a été reversé. Un paiement au montant divergent la retient tant que l'équipe ne l'a pas réglé. Ensuite l'abonnement aux webhooks est supprimé chez Jèko, les clés et le numéro sont effacés (le compte passe `CLOSED`) et `payments.account.closed` est publié, aussi pour une boutique sans compte. Commerce redemande chaque jour tant qu'il n'a pas cette confirmation : elle est alors publiée de nouveau. L'empreinte du numéro est effacée trois ans après (`butiki.privacy.fingerprint-retention`).

`commerce.shop.reopened` (`reopenedAt`) arrive dans la même file que `commerce.shop.closed`, pour garder leur ordre : Paiements abandonne une fermeture pas encore faite. Un compte déjà fermé n'est pas rétabli.

`commerce.shop.purge-announced` prévient le propriétaire avant l'effacement (`butiki.privacy.purge-notice`, 7 jours). Il porte `shopName`, `shopCountry`, `purgeAt` et `merchant` (téléphone, e-mail) : Notifications a effacé son contact à la fermeture du compte de paiement et n'enregistre pas celui-ci. L'effacement attend la confirmation de Paiements et la fin du préavis. Les commandes sans fiche client effacées à ce moment sont annoncées par `commerce.customer.erased` sans `shopCustomerId`.

`commerce.shop.domain-failing` prévient le propriétaire qu'un domaine personnalisé ne passe plus le contrôle DNS. Il porte `shopName`, `shopCountry`, `host`, `disabledFrom` et `merchant` (téléphone, e-mail, pris des informations légales). La file `notifications.shop-domain` doit exister avant le premier envoi : déployer Notifications avant Commerce.

Les files `payments.shop-closed`, `notifications.shop-closed`, `notifications.shop-purge` et `commerce.account-closed` doivent exister avant le premier envoi : déployer Paiements et Notifications avant Commerce. Le consommateur de `commerce.account-closed` se coupe avec `butiki.shop.consumers.enabled=false`.

La file `commerce.account-identity` donne à Boutique le statut du compte de paiement, d'où vient le badge « Identité du vendeur vérifiée » : la déclarer avant qu'un compte devienne actif, car un statut publié sans elle ne revient pas. Le consommateur se coupe avec `butiki.shop.consumers.enabled=false`.

Quand le compte de paiement passe `READY`, Commerce publie `commerce.shop.payment-ready` avec le pays de la boutique et le contact du commerçant (téléphone, e-mail) : une boutique sans commande est ainsi prévenue, sans que Paiements publie de numéro.

`commerce.order.created` porte, en plus des lignes et du client, la boutique (`shopName`, `shopSlug`, `shopCountry`), le contact du commerçant (`merchant.phone` et `merchant.email`, pris des informations légales), le mode de réception (`delivery` : mode, commune, quartier, frais) et `createdAt`, tous facultatifs. Le repère donné au livreur reste dans la commande : il n'est pas publié. Avec un code promo, `discountAmount` (la remise, déjà déduite de `totalAmount`) et `promoCode` s'y ajoutent, facultatifs : `clientIpHash` (HMAC-SHA256 hexadécimal de l'adresse IP du client, clé `RISK_IP_KEY`) s'y ajoute aussi, absent sans adresse : l'adresse en clair ne sort jamais de Commerce ; le consommateur de Notifications ne lit que les champs dont il a besoin et ignore les autres.

`commerce.order.awaiting-payment` accompagne une commande à payer en ligne : montants (prix, frais, total), taux appliqués, fin de la réservation du stock et domaine de la boutique. Elle porte la même transaction que la commande et sa réservation.

`commerce.order.preparing`, `shipped` et `delivered` ne portent que `orderId` et `orderNumber` : le consommateur relit le reste dans `commerce.order.created`.

Le stock est réservé dans la transaction de la commande, sans événement ([ADR 0019](adr/0019-reservation-du-stock-dans-la-transaction-de-la-commande.md)) : le catalogue ne consomme plus `commerce.order.created`, et `commerce.stock.reserved` n'est écrit que pour une commande à payer en ligne (avec `expiresAt`). Les annulations (`commerce.order.cancelled`, y compris `PAYMENT_EXPIRED` à l'expiration de la réservation) rendent le stock dans la transaction de l'annulation.

**Abonnements.** Mêmes événements de paiement que les commandes ([ADR 0023](adr/0023-abonnement-des-commercants.md)) : `commerce.subscription.awaiting-payment` porte l'échéance (`chargeId`, période, montants, taux, pays) et Paiements crée la demande sur le compte Jèko de Butiki de ce pays. `payments.payment.confirmed` revient avec `purpose = SUBSCRIPTION` et `orderId` égal à `chargeId` ; le module commandes l'ignore, le module abonnements le lit dans sa file `commerce.subscription-payments` et prend l'heure du paiement (`occurredAt` de l'enveloppe), pas l'heure de traitement, comme début de période. `commerce.subscription.awaiting-payment` est écrit dans l'outbox à chaque clic « Payer » (ou paiement par le lien de renouvellement), pas à la création de l'échéance : Paiements garde l'essai ouvert ou payé et n'en crée un nouveau qu'après un échec. L'échéance du renouvellement est créée seule, sans événement, 5 jours avant la fin de la période. Un second paiement d'une échéance déjà payée est écrit au journal (`DOUBLE_PAYMENT`) et donne un mois en crédit ; un paiement dont l'échéance, le montant ou la devise ne correspondent pas part en file morte. `payments.payment.failed` porte aussi `purpose` ; le module commandes ignore les échecs d'abonnement.

`commerce.subscription.changed` est publié à chaque changement de statut et à chaque étape du calendrier, que la tâche planifiée de Commerce atteint d'après les dates enregistrées ; `notice` dit laquelle (fin d'essai proche, lien à J-5, rappel à J-1, grâce, veille de la pause, pause, activation). Notifications n'a donc rien à planifier : il choisit le canal (deux SMS au plus par période, le reste par e-mail). `commerce.subscription.invoice-issued` annonce une facture ; il ne contient pas de lien vers le PDF, qui ne se télécharge qu'une fois connecté.

Règles :

- Nom `<service>.<agrégat>.<fait au passé>` : un événement décrit un fait, pas un ordre.
- Ajouter un champ facultatif reste compatible. Retirer, renommer ou rendre obligatoire un champ crée une `v2`, publiée en parallèle le temps que les consommateurs migrent.
- Publication via une table outbox, dans la même transaction que le changement d'état. Livraison « au moins une fois » : le consommateur ignore un `id` déjà traité.
- Montants en entiers, en unités mineures de la devise, toujours avec `currency` (ISO 4217, celle de la boutique). Le minimum de données personnelles.

## Relais outbox

Chaque producteur a ses tables `<schéma>.outbox_events` (mêmes colonnes), écrites dans la transaction du changement : une par module dans Commerce, une dans Paiements, une dans Identité. Le relais commun (`services/messaging`) passe toutes les secondes dans chaque service :

1. lit un lot d'événements non publiés, `FOR UPDATE SKIP LOCKED` (plusieurs instances se partagent le travail sans doublon) ;
2. publie sur l'exchange du service (`butiki.commerce`, `butiki.payments`, `butiki.identity`) et attend la confirmation de RabbitMQ ;
3. marque le lot publié (`published_at`), dans la même transaction que la lecture.

RabbitMQ indisponible : rien n'est marqué, le relais réessaie après 1 s, 2 s, 4 s… jusqu'à 1 min. La jauge `butiki_outbox_pending` (par table) montre le retard. Réglages : `butiki.outbox.tables` et `butiki.outbox.exchange` ; `butiki.outbox.enabled=false` coupe le relais. Une purge supprime chaque heure les événements publiés depuis plus de 7 jours (`butiki.outbox.retention`, `butiki.outbox.purge-interval`) ; les non publiés restent.

## RabbitMQ

| Élément              | Règle                                                                      | Exemple                       |
| -------------------- | -------------------------------------------------------------------------- | ----------------------------- |
| Exchange             | `topic` durable, un par service producteur : `butiki.<service>`            | `butiki.commerce`             |
| Clé de routage       | le `type` de l'événement                                                   | `commerce.stock.reserved`     |
| File                 | durable, une par consommateur et par usage : `<consommateur>.<usage>`      | `payments.stock-reserved`     |
| File morte           | `x-dead-letter-exchange = butiki.dlx`, file `<file>.dlq`                   | `payments.stock-reserved.dlq` |
| Nouvelles tentatives | 3 essais à délai croissant, puis DLQ ; alerte si une DLQ n'est pas vide    |                               |
| Messages             | persistants, `application/json`, en-têtes `message_id` et `correlation_id` |                               |

### Files du worker de notifications

| File                            | Événements                                                              | Messages mis en file                                                           |
| ------------------------------- | ----------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| `notifications.order-created`   | `commerce.order.created`                                                | accusé de réception au client, alerte au commerçant                            |
| `notifications.order-status`    | `commerce.order.paid`, `preparing`, `shipped`, `delivered`, `cancelled` | message de suivi au client (voir ci-dessous)                                   |
| `notifications.payouts`         | `payments.payout.completed`, `payments.payout.blocked`                  | reversement fait ou bloqué, au commerçant                                      |
| `notifications.payment-ready`   | `commerce.shop.payment-ready`                                           | compte de paiement prêt, au commerçant                                         |
| `notifications.refunds`         | `payments.refund.completed`, `payments.refund.blocked`                  | remboursement fait, au payeur ; à faire soi-même, au commerçant                |
| `notifications.subscriptions`   | `commerce.subscription.invoice-issued`                                  | facture disponible, au commerçant, par e-mail                                  |
| `notifications.customer-erased` | `commerce.customer.erased`                                              | aucun ; annule et efface                                                       |
| `notifications.risk`            | `payments.risk.flagged`                                                 | contrôle en cours ou reversements retenus, au commerçant, par e-mail seulement |
| `notifications.shop-closed`     | `payments.account.closed`                                               | aucun ; efface le contact du commerçant                                        |
| `notifications.shop-purge`      | `commerce.shop.purge-announced`                                         | effacement à venir, au propriétaire                                            |
| `notifications.shop-domain`     | `commerce.shop.domain-failing`                                          | domaine à corriger, au propriétaire                                            |

Les messages de paiement vont à l'adresse du commerçant s'il y en a une, sinon à son numéro, pris du dernier `commerce.order.created` de la boutique (ou de `commerce.shop.payment-ready`). En mode économe, un reversement fait ne donne jamais de SMS. Sans contact connu, rien n'est envoyé.

Par défaut (`butiki.notifications.reduced-sms`), seuls `shipped` et `cancelled` donnent un message, et un seul par commande ; l'alerte du commerçant part par e-mail s'il y a `merchant.email`, sinon par SMS.

Ce sont des files `quorum` : `x-dead-letter-exchange = butiki.dlx`, `x-dead-letter-routing-key = <file>`, `x-delivery-limit = 5` (reprises après un plantage). Chaque file morte `<file>.dlq` est liée à `butiki.dlx` avec le nom de la file pour clé.

Un changement de statut traité avant l'`order.created` de sa commande (contact encore inconnu) est réessayé, puis part en file morte d'où il se rejoue.

Les messages de commande contiennent un lien court `<boutique>.butiki.ci/s/<code>`. Le code (12 caractères) est un HMAC de la commande, calculé par Commerce et Notifications avec la même clé (`TRACKING_CODE_KEY`) : Commerce n'en garde que l'empreinte, Notifications le recalcule à l'écriture du message. Changer la clé casse les liens des messages à venir sur les commandes existantes.

Le consommateur écrit seulement en base, puis accuse réception après la validation de la transaction (marque de dédoublonnage dans `processed_events` et effets ensemble ; un doublon est accusé sans rien faire). Prefetch 10, de 1 à 4 consommateurs.

| Cas                                                     | Résultat                             |
| ------------------------------------------------------- | ------------------------------------ |
| JSON invalide, enveloppe non conforme, version inconnue | file morte tout de suite             |
| Autre type d'événement                                  | accusé, compteur `outcome=ignored`   |
| Erreur passagère (base indisponible…)                   | 3 essais (1 s, 2 s), puis file morte |

**Moteur de risque.** La file `payments.risk` (quorum, avec sa `.dlq`, prefetch 10, un seul consommateur) est liée à `commerce.order.created`, `commerce.order.cancelled`, `commerce.order.refunded` (exchange `butiki.commerce`) et `payments.payment.failed`, `payments.payment.confirmed` (exchange `butiki.payments`) ; les paiements d'abonnement (`purpose = SUBSCRIPTION`) sont ignorés. Dans une seule transaction : marque de dédoublonnage, observation, règles, dossier. Le moteur ne publie rien et ne bloque aucun flux : une panne ne fait que remplir sa file. `commerce.order.created` peut porter `clientIpHash` (facultatif) ; sans lui, la règle `IP_BURST` reste inactive. Réglages : `butiki.risk.enabled`, `butiki.risk.shadow` (vrai par défaut : tout est calculé, aucune alerte ni retenue) et `butiki.risk.rules.<règle>.{threshold,window,points,enabled}`. Jauges `butiki_risk_cases_open{level}` et `butiki_risk_dlq` (doit rester à 0).

**Retenue et alerte.** Seulement hors mode observation (`butiki.risk.shadow=false`). Quand un dossier atteint le palier REVIEW et que `butiki.risk.auto-hold.enabled=true` (faux par défaut), les reversements de la boutique sont retenus `butiki.risk.auto-hold.duration` (48 h par défaut) : la colonne `merchant_accounts.risk_hold_until` s'ajoute à la retenue du changement de numéro, le plus lointain des deux gagne, et les reversements en attente passent à l'état `HOLD` jusqu'à cette date. Un administrateur lève ou prolonge la retenue par `/admin/risk/cases/{id}/decision` (`RELEASE_HOLD`, `EXTEND_HOLD` avec `extendHours`, au plus `butiki.risk.auto-hold.max-extension`, 7 jours par défaut) ; chaque décision est écrite en ajout seul dans `risk_decisions`, et une retenue levée n'est pas reposée par le même dossier. En observation, rien n'est retenu ni publié, mais le dossier porte `wouldHold` quand il aurait retenu. Dès que le dossier atteint MERCHANT puis REVIEW, `payments.risk.flagged` est publié une fois par palier atteint, par l'outbox de Paiements, avec `caseId`, `level`, `subjectType`, `orderId` (commande seulement), `score`, `rules` (codes de règles), `held` et `holdUntil` : aucun nom, numéro ni adresse. `notifications.risk` (quorum, avec sa `.dlq`) le transforme en un e-mail au commerçant, en français ou en anglais selon le pays de la boutique ; sans adresse e-mail, ou en mode observation, rien n'est envoyé. Compteurs `butiki_risk_holds_total` et `butiki_risk_flagged_total{level}`.

Les files mortes de Paiements (`payments.order-awaiting-payment`, `order-cancelled`, `order-paid`, `order-refunded`, `order-payment-declined`, `shop-closed`, chacune avec son `.dlq`) sont lues toutes les 5 minutes : la jauge `butiki_payments_dlq{queue}` doit rester à 0, et chaque lecture non nulle écrit une ligne d'erreur. Un message de `payments.order-paid.dlq` est un reversement jamais créé.

Rejeu : dans la console RabbitMQ (http://localhost:15672), file `….dlq`, « Move messages » vers l'exchange d'origine (`butiki.commerce` ou `butiki.payments`) avec la clé d'origine, une fois la cause corrigée. À faire avant 30 jours : au-delà, la marque de dédoublonnage est purgée et l'événement serait traité de nouveau. La jauge `butiki_notifications_dlq` doit rester à 0.
