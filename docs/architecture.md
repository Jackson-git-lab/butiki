# Architecture de Butiki

Vue d'ensemble technique. Les raisons de chaque choix sont dans les [décisions d'architecture](adr/).

## Principes directeurs

1. **Lire vite, écrire sûr.** La lecture de vitrine (95 % du trafic) est servie par le CDN et le cache ; les écritures passent par des transactions et des messages fiables.
2. **Sans état.** Toutes les instances applicatives sont sans état ; l'authentification repose sur des JWT ([ADR 0009](adr/0009-authentification-sans-etat-jwt-rs256-et-cookie.md)).
3. **Pas d'attente synchrone vers l'extérieur.** SMS, e-mails et suites de paiement passent par RabbitMQ.
4. **Savoir récupérer.** Timeouts, retries idempotents, circuit breakers, sauvegardes testées.
5. **Commencer simple, découper au bon endroit.** Trois déployables métier au lancement, avec les frontières des neuf services ([ADR 0003](adr/0003-services-spring-boot-par-domaine-trois-deployables.md)).
6. **Open source et frugalité.** 20 000 FCFA par mois au lancement, SMS compris, sur un seul serveur ([ADR 0022](adr/0022-demarrer-sur-un-seul-serveur.md)) ; deux serveurs ensuite ([ADR 0010](adr/0010-demarrer-sur-deux-vps-avec-docker-compose.md)). Logiciels libres ([ADR 0011](adr/0011-logiciels-open-source-et-offres-gratuites-remplacables.md)).

## Niveau 1 : contexte

```mermaid
flowchart TB
  acheteur(["Acheteur<br/>smartphone, réseau mobile"])
  commercant(["Commerçant et son équipe"])
  equipe(["Équipe Butiki<br/>support, administration"])

  butiki["Butiki<br/>vitrines, back-office, commandes,<br/>paiements, abonnements"]

  wave["Wave via Jèko<br/>compte Wave du commerçant"]
  carte["Paystack (carte, selon le pays)<br/>compte marchand du commerçant"]
  sms["SMS selon le pays / WhatsApp"]
  mail["Service d'e-mail"]
  google["Google<br/>OpenID Connect"]

  acheteur -- "consulte une boutique, commande, paie" --> butiki
  commercant -- "gère sa boutique, ses produits, ses commandes" --> butiki
  equipe -- "modère, assiste (VPN)" --> butiki
  butiki -- "demandes de paiement, reversements, vérification" --> wave
  butiki -- "page de paiement hébergée" --> carte
  wave -- "webhooks" --> butiki
  carte -- "webhooks" --> butiki
  butiki -- "OTP, alertes de commande" --> sms
  butiki -- "confirmations, factures" --> mail
  butiki -- "connexion" --> google
```

Butiki ne détient jamais l'argent ([ADR 0013](adr/0013-butiki-n-encaisse-jamais-chaque-commercant-recoit.md)). Pour Wave, le client paie dans le magasin Jèko du commerçant, et Paiements reverse le prix sur son compte Wave ([ADR 0021](adr/0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md)) ; pour la carte, l'argent va au compte marchand du commerçant. Seuls les abonnements des commerçants arrivent sur le compte Jèko de Butiki ([ADR 0023](adr/0023-abonnement-des-commercants.md)). Prestataires, clés de test et vérification des webhooks : [prestataires.md](prestataires.md).

## Pays

Butiki couvre les pays où Wave fonctionne ([ADR 0018](adr/0018-butiki-couvre-les-pays-ou-wave-fonctionne.md)). Le **pays est un attribut de la boutique**, choisi à l'inscription et fixé ensuite. Il donne :

- la **devise** : montants en unités mineures ISO 4217 (XOF, XAF, GNF, UGX sans décimales ; GMD, SLE au centième), convertis seulement à l'affichage et vers les prestataires ;
- l'**indicatif et les règles de téléphone** : libphonenumber côté serveur (mobile exigé pour un client), table légère de `countries.ts` dans le navigateur ;
- la **langue par défaut de la vitrine** (anglais en Gambie, en Sierra Leone et en Ouganda) et le **fuseau** d'affichage des heures ;
- les **moyens de paiement** (Wave et paiement à la livraison partout, carte là où le prestataire est ouvert) et le **fournisseur de SMS**.

Le référentiel commun (code, indicatif, devise, décimales, langue, fuseau) est `contracts/countries.json` ; `packages/ui/src/lib/countries.ts` y ajoute ce qui ne sert qu'à l'écran (regroupement des chiffres, villes et zones d'exemple). Le domaine et l'hébergement sont les mêmes pour tous les pays. Les règles de protection des données de chaque pays sont dans `contracts/privacy-rules.json` ([ADR 0028](adr/0028-donnees-personnelles-export-suppression-conservation.md)).

## Niveau 2 : conteneurs

```mermaid
flowchart TB
  subgraph internet["Internet"]
    navigateur(["Navigateurs<br/>acheteurs et commerçants"])
    psp["Wave, Paystack"]
  end

  cdn["CDN Cloudflare<br/>cache, anti-DDoS"]
  caddy["Caddy<br/>TLS (Let's Encrypt, autorité locale pour l'administration), domaines des commerçants"]

  subgraph front["Applications front"]
    vitrine["Vitrine<br/>Next.js (SSR), PWA"]
    backoffice["Back-office<br/>React + Vite (SPA)"]
    admin["Administration<br/>React + Vite, VPN seulement"]
  end

  gateway["Passerelle API<br/>Spring Cloud Gateway<br/>JWT, limitation de débit, corrélation"]

  subgraph services["Services Spring Boot 4 (Java 21), réseau privé"]
    identity["Identité<br/>comptes, OTP, Google, TOTP, JWT"]
    commerce["Commerce<br/>boutique, catalogue, commandes, abonnements"]
    payments["Paiements<br/>sessions, webhooks, journal immuable"]
    notifications["Notifications (worker)<br/>SMS, WhatsApp, e-mail"]
  end

  subgraph donnees["Données (réseau privé WireGuard)"]
    pg[("PostgreSQL 16<br/>une base par service")]
    valkey[("Valkey<br/>cache, OTP, débit, révocation")]
    rabbit[["RabbitMQ<br/>événements, DLQ"]]
    s3[("Garage (S3)<br/>images, factures (privé)")]
  end

  navigateur --> cdn --> caddy
  caddy --> vitrine
  caddy --> backoffice
  caddy --> admin
  caddy --> gateway
  psp -- "webhooks" --> caddy
  vitrine --> gateway
  gateway --> identity
  gateway --> commerce
  gateway --> payments
  gateway -. "compteurs, révocation" .-> valkey

  identity --> pg
  identity --> valkey
  commerce --> pg
  commerce --> valkey
  commerce --> s3
  payments --> pg
  payments -- "appels sortants (Resilience4j)" --> psp

  commerce <--> rabbit
  payments <--> rabbit
  identity --> rabbit
  rabbit --> notifications
  notifications --> pg
```

| Conteneur     | Rôle                                                                                                                                       | Données                           |
| ------------- | ------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------- |
| Passerelle    | Point d'entrée unique : routage, validation des JWT, limitation de débit, `X-Correlation-Id`, CORS                                         | Valkey (compteurs)                |
| Identité      | Comptes, rôles, appartenance aux boutiques, codes de connexion par SMS ou e-mail (sans mot de passe), Google, TOTP, émission des JWT, JWKS | `identity`, Valkey                |
| Commerce      | Boutiques, catalogue, stock, commandes (saga), abonnements, en modules séparés                                                             | `commerce` (un schéma par module) |
| Paiements     | Wave via Jèko et carte avec les identifiants du commerçant, webhooks, rapprochement, reversements                                          | `payments`                        |
| Notifications | Consomme les événements et envoie SMS, WhatsApp, e-mails, avec nouvelles tentatives                                                        | `notifications`                   |

## Flux critique : une commande payée par Wave

```mermaid
sequenceDiagram
  autonumber
  actor A as Acheteur
  participant C as Commerce (commandes)
  participant K as Commerce (catalogue)
  participant P as Paiements
  participant W as Jèko (magasin du commerçant)
  participant N as Notifications

  A->>C: Valider la commande
  C->>K: Réserver le stock 15 min (même transaction)
  C->>C: Commande EN_ATTENTE_PAIEMENT + outbox CommandeCréée et CommandeÀPayer (même transaction)
  C-->>P: CommandeÀPayer
  P->>W: Créer la demande de paiement (référence unique)
  W-->>A: Page ou QR code de paiement
  A->>W: Payer
  W->>P: Webhook signé
  P->>W: Vérifier le statut
  P-->>C: PaiementConfirmé
  C->>C: Commande PAYÉE
  C-->>N: CommandePayée
  N-->>A: SMS de confirmation (sauf en mode économe)
```

Un paiement échoué n'annule pas la commande : le client peut réessayer tant que le stock est réservé ([ADR 0021](adr/0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md)). À l'expiration des 15 minutes, une tâche du catalogue rend le stock et la commande est annulée dans la même transaction. Un paiement confirmé après cette annulation reprend la commande si le stock est encore là ; sinon Commerce publie `commerce.order.payment-declined` pour que Paiements rembourse.

### Remboursement et rapprochement

Seul le propriétaire de la boutique rembourse, par `POST /shops/{shopId}/orders/{orderId}/refund` : la commande passe `REFUNDED` et Commerce publie `commerce.order.refunded` avec le mode demandé (voir [événements](evenements.md)). Paiements verrouille le paiement, annule le reversement s'il n'est pas parti, puis transfère **le prix payé** (jamais les frais d'encaissement) du magasin Jèko de la boutique vers **le numéro du payeur**, seul destinataire possible. Ce numéro est chiffré et effacé après 90 jours ; sans lui, le remboursement est bloqué et le reversement reste. Un paiement n'a qu'un remboursement, et un paiement déjà reversé (ou dont le reversement a pu partir) ne se rembourse pas depuis le magasin : le commerçant rembourse lui-même, par Wave, puis le déclare (`DECLARED_BY_MERCHANT`, montant et date), ce qui reste possible après un transfert bloqué dont rien n'est parti ; le reversement annulé pour ce transfert est alors rouvert. Le même chemin sert `commerce.order.payment-declined`.

**Changement du numéro Wave** (cible préférée d'un voleur de compte) : propriétaire seulement, connecté depuis moins de 10 minutes (claim `auth_time`), une fois par semaine au plus (un changement annulé par le lien compte, pas celui que le propriétaire connecté annule ni une demande jamais confirmée). Identité envoie un code au nouveau numéro, puis alerte l'ancien numéro et le propriétaire avec un lien d'annulation qui ne demande pas de connexion. Les reversements sont retenus 24 h ; le nouveau contact Jèko n'est créé qu'ensuite, et rien ne part vers l'ancien numéro tant qu'il ne l'est pas.

Une fois par jour (`butiki.payments.reconciliation.interval`), Paiements rapproche ses propres tables et expose des jauges `butiki_payments_reconciliation_*` : paiements dont les frais prélevés dépassent les frais attendus (`fees_over`, `fees_gap`), paiements réussis ni reversés ni remboursés (`payments_orphan`), montants divergents (`payments_mismatch`), reversements et remboursements bloqués, ou dont l'essai en cours est sans résultat depuis plus d'une heure (`payouts_*`, `refunds_*`), date du dernier passage (`last_run`). Le virement quotidien des abonnements ajoute `platform_unswept` (encaissements d'abonnement non virés depuis plus de 48 h), `platform_payouts_blocked`, `platform_payouts_stuck` et `platform_payouts_late` (virement pas payé 48 h après sa création : retenue, contact indisponible, essais qui n'aboutissent pas), ainsi que `platform_contact_held` (pays dont le contact est retenu), lue à chaque relevé et non une fois par jour. La jauge `butiki_payments_dlq{queue}` suit les files mortes. Toute valeur différente de 0 est une alerte, hors `fees_gap` et `last_run`, qui se lisent en courbe.

Chaque nuit (`butiki.payments.reconciliation.statement-cron`), Paiements lit aussi le relevé de chaque magasin chez Jèko (`GET /partner_api/transactions`, sept derniers jours, et plus loin tant qu'un écart reste ouvert, 89 jours au plus) et le compare à ses paiements, reversements, remboursements et virements vers Butiki : mouvement inconnu ici ou chez Jèko, statut ou montant différent, mouvement en double. Les écarts sont écrits dans `payments.statement_gaps` et clos quand un relevé ne les montre plus ; rien n'est corrigé seul. Jauges `butiki_payments_reconciliation_statement_{gaps,unread,last_run}`.

**Virement quotidien des abonnements.** Une fois par jour, à partir de `butiki.payments.platform-payout.run-at` (heure locale du pays, 01:00 par défaut), Paiements additionne le prix des abonnements encaissés et pas encore reversés, et le découpe en virements d'au plus `max-amount` (2 000 000). Chaque paiement n'entre que dans un virement (`platform_payout_items`, unique par paiement) et un seul jour est préparé par pays (`UNIQUE (country, business_day, chunk)`, verrou en base entre instances). Une fois le jour préparé, les paiements confirmés ensuite attendent le lendemain ; si le passage de l'heure n'a rien trouvé à reverser, le premier paiement confirmé déclenche le virement du jour. Le virement suit les règles des reversements : essai enregistré avant l'envoi, renvoi à l'identique avec la même référence (`B…`), `BLOCKED` sur refus définitif. Le seul destinataire est le contact Wave de Butiki ; si le numéro configuré change, les virements sont retenus 24 h avec une alerte avant la création du nouveau contact.

## Abonnement des commerçants

Décisions : [ADR 0023](adr/0023-abonnement-des-commercants.md). Le module `subscriptions` de Commerce tient les offres, les prix par devise, les essais, les périodes, les échéances, les factures et les quotas ; Paiements encaisse sur le **compte Jèko de Butiki** du pays et reverse chaque jour vers le Wave de Butiki.

```mermaid
sequenceDiagram
  autonumber
  actor M as Propriétaire
  participant S as Commerce (abonnements)
  participant P as Paiements
  participant W as Jèko (magasin de Butiki)

  M->>S: Payer (back-office ou lien de renouvellement)
  S->>S: Échéance ouverte (créée ou rendue) + outbox AbonnementÀPayer
  S-->>M: paymentToken
  S-->>P: AbonnementÀPayer
  P->>W: Demande de paiement (clé de Butiki, choisie par purpose)
  M->>W: Payer par Wave
  W->>P: Webhook signé (secret du compte de Butiki)
  P->>W: Vérifier le statut
  P-->>S: PaiementConfirmé (purpose = SUBSCRIPTION)
  S->>S: Échéance PAYÉE, période prolongée, facture émise
```

États : `TRIALING` → `ACTIVE` (paiement) → `PAST_DUE` (échéance passée, 7 jours de grâce) → `PAUSED` (boutique en pause, données gardées) ; `TRIAL_ENDED` à la fin de l'essai ; `CLOSED` à la fermeture. Un paiement remet en `ACTIVE` depuis n'importe quel état. La boutique n'est publiable et visible qu'en `ACTIVE` et `PAST_DUE` ; la pause (`shop.shops.paused_at`) est distincte de la modération (`SUSPENDED`) et n'arrête ni les commandes en cours, ni les reversements. Une échéance ouverte garde son prix quand le tarif change, et l'abonnement annonce le prix à venir (`upcomingPrice`). Périodes en mois civils dans le fuseau du pays ; un paiement pendant la grâce prolonge depuis la fin de la période précédente.

| Route                                                | Accès                          | Rôle                                                                                                                                                                                                                                   |
| ---------------------------------------------------- | ------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /shops/{shopId}/subscription`                   | propriétaire                   | statut, offre, dates, échéance ouverte, `paymentAvailable`, quotas                                                                                                                                                                     |
| `GET /public/plans?country=CC`                       | public                         | offres et prix dans la devise du pays                                                                                                                                                                                                  |
| `POST /shops/{shopId}/subscription/checkout`         | propriétaire                   | `{ planCode, expectedGrossAmount }` → `{ chargeId, paymentToken, grossAmount, feeAmount, currency }` ; idempotent par l'échéance ouverte unique par boutique ; 409 `subscription.amount-changed` ou `subscription.payment-unavailable` |
| `GET /shops/{shopId}/subscription/checkout`          | propriétaire                   | dernière échéance (`OPEN`, `PAID`, `CANCELLED`) avec son `paymentToken` ; 404 `subscription.no-checkout`                                                                                                                               |
| `GET /public/renewals/{token}`, `POST …/checkout`    | public, jeton, limite de débit | page du lien et paiement (`expectedGrossAmount` facultatif, 409 `subscription.amount-changed` s'il a changé) ; 404 identique pour un jeton faux ou une période payée                                                                   |
| `GET /shops/{shopId}/invoices`, `GET …/{id}/pdf`     | propriétaire                   | liste ; PDF renvoyé par Commerce en pièce jointe                                                                                                                                                                                       |
| `POST /webhooks/jeko/platform/{country}` (Paiements) | signature                      | webhook du compte de Butiki                                                                                                                                                                                                            |
| `POST /shops/{shopId}/publish` (existant)            | inchangé                       | 409 `shop.subscription-required` hors `ACTIVE` et `PAST_DUE`                                                                                                                                                                           |
| `GET /admin/plans`                                   | équipe                         | offres, prix en vigueur et à venir, durée de l'essai                                                                                                                                                                                   |
| `POST /admin/plans/{code}/prices`                    | `ADMIN`, code récent           | prix daté, 30 jours de préavis ; motif journalisé                                                                                                                                                                                      |
| `PUT /admin/plans/{code}/availability`               | `ADMIN`, code récent           | mise en vente ou retrait ; motif journalisé                                                                                                                                                                                            |

Dans le code, les modules ne se connaissent pas : `shop` publie `ShopCreated` (l'essai s'ouvre dans la transaction de création), interroge `PublicationGate` avant de publier et implémente `ShopPause` ; le catalogue lit `PlanLimits` et implémente `CatalogUsage` (produits utilisés, pour `GET …/subscription`) ; tout cela vit dans `commerce-tenancy`, comme la formule des frais (`PaymentFees`). La tâche planifiée des abonnements (`butiki.subscriptions.scheduler.*`) calcule les pas à partir des dates enregistrées. Le propriétaire n'a qu'un essai : sa boutique suivante démarre en `TRIAL_ENDED`. Le lien de renouvellement est `base64url(boutique, début de la période due) + "." + base64url(HMAC-SHA256 tronqué à 128 bits)` avec `RENEWAL_LINK_KEY` : il ne désigne que la période due et ne mène plus nulle part une fois payée. Le pas de J-5 (`RENEWAL_OPENED` au journal) crée l'échéance sans rien demander à Paiements ; payer d'avance n'est possible que dans cette fenêtre, et pas du tout avec un mois en crédit (409 `subscription.not-due`). Une période payée hors ligne s'enregistre par `POST /admin/shops/{shopId}/subscription/manual-period` (rôle `ADMIN`, couverte par la route `/admin/shops/**` de la passerelle) ; une panne ou l'absence de compte de paiement dans un pays retarde la pause au lieu de la déclencher.

Le catalogue refuse un produit au-delà du quota de l'offre (409 `catalog.quota-reached`) ; pendant l'essai, `butiki.catalog.max-products` s'applique. Paiements n'utilise jamais la clé d'un commerçant pour un abonnement, ni celle de Butiki pour une commande. Le montant est recalculé par Commerce (le navigateur n'envoie que l'offre et le montant attendu) et revérifié par Paiements contre les taux maximaux du compte de Butiki.

## Commande

`POST /orders` (hors de `/public`, où le jeton est ignoré) accepte un invité comme un client connecté : le chemin est déclaré dans `butiki.security.optional-auth-paths`. Un jeton présent est lu et la commande est rattachée à son compte (le `sub`, jamais le corps) ; un jeton invalide est refusé en 401, pas traité comme un invité. Le jeton CSRF n'est exigé que si le navigateur envoie le cookie `butiki_access`.

- **Recalcul** : le navigateur envoie les lignes qu'il a vues et le total attendu. Commerce relit les prix et le stock, calcule les frais de livraison (commune ou retrait) et refuse la commande si quelque chose a changé (409 `order.cart-changed` avec le panier à jour, ou `order.total-changed`). Seules les valeurs calculées sont enregistrées.
- **Points de retrait** (offre Business, `PICKUP`) : `orders.pickup_points`, géré par `/shops/{shopId}/delivery/pickup-points`. Un seul point actif est choisi d'office ; avec plusieurs, la validation du panier et la commande exigent `pickupPointId` (409 `delivery.pickup-point-required`, ou `delivery.pickup-point-unavailable` si le point choisi n'est plus proposé, sans en substituer un autre). Le nom et l'adresse sont copiés sur la commande. Sans l'offre, les points sont gardés mais masqués. Pas de stock par point.
- **Stock** : réservé dans la transaction de la commande ([ADR 0019](adr/0019-reservation-du-stock-dans-la-transaction-de-la-commande.md)). `stockQuantity` est le stock disponible, décrémenté par une instruction conditionnelle protégée par la `version` du produit. Stock pris par une autre commande entre-temps : 409 `order.cart-changed` avec le panier à jour ; article très sollicité : 503 `order.stock-busy` (`Retry-After: 1`). L'annulation rend le stock ; le paiement en ligne, ou sinon la remise au client, le sort définitivement. Paiement en ligne : la réservation expire après `butiki.stock.reservation-ttl` (15 min) et la commande impayée est annulée.
- **Idempotence** : l'en-tête `Idempotency-Key` (UUID tiré par le navigateur) est obligatoire. Un renvoi avec le même contenu rend la même commande (200, `Idempotent-Replayed: true`) ; la même clé avec un autre contenu est refusée (422). Deux envois simultanés sont départagés par la contrainte d'unicité `(shop_id, idempotency_key)`.
- **Numéro** : `orders.order_number_counters`, un compteur par boutique à partir de 1001, incrémenté dans la transaction de la commande.
- **Paiement** : à la livraison si la boutique l'a activé ; Wave si son pays est ouvert dans `butiki.payments.online` et son compte de paiement prêt (`paymentMethods` et `onlinePayments` dans `GET /public/shops/{slug}/delivery`, frais et total par moyen dans la validation du panier). Les frais sont payés par le client : la commande garde le prix (`total_amount`), les frais, le montant payé et les taux. La réponse donne `paymentToken` (identifiant de la commande signé avec `PAYMENT_LINK_KEY`).
- **Téléphone** : un numéro saisi sans indicatif prend celui du pays de la boutique ; il doit être un mobile de ce pays, ou un numéro international valable.
- **Limite** : 5 commandes par heure et par numéro de téléphone dans une boutique (429 `order.too-many`, `Retry-After`) ; si Valkey est en panne, les commandes passent.

### Codes promo

Le commerçant crée ses codes sous `/shops/{shopId}/promo-codes` (pourcentage ou montant fixe, minimum de panier, dates, plafond total et par client) ; ils valent pour les trois offres. Le client le saisit dans le panier : `GET /public/shops/{slug}/carts/{cartId}` et `…/validate` acceptent `?promo=CODE` (sans état, comme la commune) et rendent le panier avec `discount`, `discountAmount` et, si le code est refusé, `promoProblem` (le panier n'échoue pas pour autant). Un seul composant (`PromoPricing`) calcule la remise pour le panier et la commande, en entiers et en unités mineures : `floor(sous-total × pourcentage / 100)` plafonné, ou le montant fixe, jamais plus que le sous-total. La livraison n'est jamais remisée, mais ses frais (et la livraison offerte) se calculent sur les articles après remise ; les frais de paiement, sur le prix après remise.

À la commande, dans la transaction existante et après le stock, une mise à jour conditionnelle de `used_count` prend l'utilisation (code actif, commencé, non terminé, pas épuisé) : elle verrouille la ligne du code, si bien que N commandes simultanées sur un code à une seule utilisation n'en laissent passer qu'une. Le plafond par client compte ensuite les utilisations non rendues du même numéro. Un refus annule toute la commande : 409 `promo.rejected` avec le motif (`invalid`, `not-started`, `expired`, `min-not-reached`, `exhausted`, `customer-limit`) et le panier sans remise ; un écart de montant reste un 409 `order.total-changed`. L'annulation (par le commerçant ou à l'expiration de la réservation) rend l'utilisation une seule fois ; un paiement en retard la reprend sans revérifier les plafonds ; un remboursement ne la rend pas, la vente ayant eu lieu. Les essais de codes sont limités à 10 codes différents par minute, par adresse IP et par boutique (429 `promo.too-many`) ; si Valkey est en panne, ils passent.

### Suivi par lien

À la création, Commerce tire un jeton aléatoire (256 bits, `SecureRandom`, base64url) et ne garde que son empreinte SHA-256, dans `orders.order_tracking` (sans Row-Level Security : la commande est retrouvée par l'empreinte, puis lue sous sa boutique). Le jeton en clair n'est renvoyé que par `POST /orders` (`trackingToken`), jamais par un renvoi de la même clé d'idempotence. `GET /public/tracking/{token}` ne montre que le numéro, le statut et ses dates, la boutique, les articles, le total et le mode de livraison : aucune donnée du client. Jeton inconnu ou malformé : 404 identique ; 20 jetons inconnus en une minute depuis une même adresse (`X-Client-Ip`) : 429 `tracking.too-many`, en plus de la limite de la passerelle.

La vitrine sert le lien sur le domaine de la boutique (`/suivi/{jeton}`, hors index) et le refuse si la commande est d'une autre boutique. Le lien est affiché à la confirmation de commande. Les SMS en portent un plus court, `/s/{code}` (12 caractères, redirigé vers `/suivi/{code}`) : un HMAC de la commande dont Commerce ne garde aussi que l'empreinte, accepté par le même `GET /public/tracking/{token}`.

### Côté commerçant

`/shops/{shopId}/orders` (propriétaire ou employé de la boutique, vérifié comme les autres routes `/shops/{shopId}/…`) : liste paginée, filtrable par `status`, détail avec historique, `POST /{orderId}/refund` (propriétaire seulement) et `POST /{orderId}/status` pour passer à `PREPARING`, `SHIPPED`, `DELIVERED` ou `CANCELLED`. Paiement à la livraison : en attente → préparation → expédition → remise, annulable jusqu'à la remise ; payée en ligne, la commande se rembourse au lieu de s'annuler. Une transition interdite donne 409 `order.transition-forbidden` ; redemander le statut déjà atteint rend la commande sans second événement. Chaque statut écrit son événement `commerce.order.*` dans la transaction du changement ; la remise sort le stock d'une commande à payer à la livraison, l'annulation le rend.

## Images de production

Les Dockerfiles sont dans `infra/docker` : `service` (les cinq services, jar découpé en couches), `static` (site public, back-office et administration, servis par Caddy sur le port 8080) et `vitrine` (Next.js autonome, port 3000). Les conteneurs tournent sans compte root et aucun secret n'est dans les images : tout se règle par variables d'environnement au démarrage, sauf les adresses publiques (`VITE_SITE_URL`, `NEXT_PUBLIC_*`), inscrites à la construction.

En local : `./infra/docker/build.sh identity`. La CI construit et analyse les images sur chaque pull request, et les publie sur `ghcr.io` (`butiki-<nom>`) depuis `main` et les tags `v*`.

## Observabilité

En production, le serveur unique du démarrage n'héberge ni Prometheus complet, ni Grafana, Loki ou Tempo ([ADR 0022](adr/0022-demarrer-sur-un-seul-serveur.md)) : ce qui suit vaut en développement et pour la cible.

Chaque service dépend du module `services/observability`, qui fixe les mêmes règles partout :

- **Métriques** : Micrometer, exposées sur `/actuator/prometheus` et lues par Prometheus. Le tableau de bord Grafana « Butiki : services » suit les quatre signaux clés : trafic, erreurs, latence (95e centile), saturation.
- **Traces** : OpenTelemetry. La passerelle ouvre la trace et la propage (`traceparent`) ; les services l'exportent en OTLP vers Tempo.
- **Journaux** : JSON (ECS) sur la sortie standard et en OTLP vers Loki, avec l'identifiant de trace et le `X-Correlation-Id`. Téléphones, e-mails, jetons et mots de passe sont masqués avant de quitter le service.

Pour suivre une requête : le client communique son `X-Correlation-Id` ; dans Tempo, il mène à la trace, et de la trace on ouvre les journaux de tous les services traversés.

## Authentification

Identité émet les jetons ([ADR 0009](adr/0009-authentification-sans-etat-jwt-rs256-et-cookie.md)) ; personne d'autre ne connaît sa clé privée.

- **Connexion** : pas de mot de passe. Un code à 6 chiffres part par SMS (`/auth/otp`, seulement vers un pays qui a un fournisseur de SMS) ou par e-mail (`/auth/email`) ; le compte est créé à la première vérification. Avec Google (`/auth/google`, OpenID Connect avec PKCE), le compte est retrouvé par l'identifiant Google, sinon rattaché par l'adresse e-mail si Google l'a vérifiée ; ensuite seuls nos propres jetons servent. Le retour de Google n'est accepté que dans le navigateur qui a commencé la connexion (cookie `butiki_google_state`, 10 minutes, empreinte du `state`). Les adresses jetables sont refusées. Après 5 codes faux depuis une même adresse IP, celle-ci ne peut plus essayer ce numéro ou cette adresse pendant 15 min, puis deux fois plus longtemps à chaque nouveau blocage (24 h au plus) ; après 20 codes faux toutes adresses IP confondues, le blocage vaut pour tout le monde. En développement, les e-mails arrivent dans Mailpit (http://localhost:8025).

- **Validation en deux étapes (TOTP)** : un compte connecté depuis moins de 10 minutes peut activer une application d'authentification (`/auth/2fa/setup`, puis `/auth/2fa/setup/confirm` avec un premier code), obtenir 10 codes de secours affichés une seule fois, les renouveler ou désactiver la validation. Le secret est chiffré en base (AES-256-GCM, clés versionnées `IDENTITY_SECRETS_KEY_<version>`, rechiffrées chaque nuit), un code ne sert qu'une fois, et 5 codes faux (application et secours confondus) bloquent le compte 15 min, puis deux fois plus longtemps. Chaque changement est noté dans un journal de sécurité en ajout seul et prévient le titulaire par e-mail ou SMS. Ensuite, la connexion (code SMS, code e-mail ou Google) ouvre une **session restreinte** : tant que le second code n'a pas été saisi (`POST /auth/2fa/verify`, avec un code de l'application ou un code de secours), ses jetons ne portent que le rôle `CUSTOMER` et aucune boutique, et les réglages de sécurité (`/me/phone`, `/auth/2fa/*`) répondent 403 `mfa.required`. La restriction est recalculée à chaque renouvellement : quand la validation est activée, les autres appareils perdent leurs rôles de boutique et de plateforme au plus tard 15 minutes plus tard. Un compte sans validation active ne voit aucun changement. Le claim `amr` des jetons liste les méthodes (`sms`, `email`, `google`, puis `otp` ou `recovery`, et `mfa`), et `auth_time` est la dernière authentification forte : saisir un code sur une session déjà complète la remet à jour, ce qui suffit pour les opérations qui exigent une connexion de moins de 10 minutes ([ADR 0024](adr/0024-validation-en-deux-etapes-totp-et-session-restreinte.md)). Ajouter ou changer le numéro de connexion (`/me/phone`) exige cette authentification récente ; le changement ferme les autres sessions du compte et prévient l'ancien numéro et l'adresse e-mail.
- **Compte acheteur** : la vitrine ouvre la session avec `scope: STOREFRONT`. Ses jetons, y compris renouvelés, n'ont que le rôle `CUSTOMER`, sans boutique ni droit d'équipe, même après le second facteur ; tant que celui-ci est attendu, Commerce refuse la lecture des commandes (403 `mfa.required`). Les jetons restent côté serveur, dans des cookies HttpOnly limités à l'hôte de la boutique ; `GET /orders/mine*` ne rend que les commandes du compte dans cette boutique.
- **Appareils connectés** : `GET /me/sessions` liste les sessions ni fermées ni expirées du compte (navigateur, dates, méthodes de connexion, jamais de ville ni d'adresse) ; `DELETE /me/sessions/{id}` en ferme une autre et `DELETE /me/sessions` toutes les autres. La session courante se ferme par la déconnexion. Aucune authentification récente n'est exigée, une session restreinte est refusée. La passerelle refuse ensuite leurs jetons d'accès ; si Valkey ne répond pas, ils vivent 15 min au plus.
- **Administration de la plateforme** : `/admin/*` et `/api/admin/*` ne sont joignables que depuis `ADMIN_ALLOWED_IPS` (adresses ou plages CIDR ; liste vide : personne, 404 comme sur les hôtes publics du Caddy), puis seulement avec un jeton `SUPPORT` ou `ADMIN` dont `amr` contient `mfa` (401 `auth.required`, 403 `auth.forbidden`). Identité ne met ces rôles dans un jeton que pour une session qui a saisi le second facteur, et le jeton ne dure que 5 minutes ; sans validation en deux étapes active, un compte de l'équipe n'a que les droits d'un acheteur. Le service refait le contrôle (`@platformAccess.admin()`) et les actions sensibles portent `@RecentAuth` (`auth_time` de moins de 10 minutes, sinon 403 `auth.reauthentication-required`). `PUT /admin/accounts/{id}/platform-role` (ADMIN, motif) change un rôle, jamais le sien ni celui du dernier ADMIN, et écrit la table `platform_role_changes`, en ajout seul ([ADR 0025](adr/0025-socle-de-securite-de-l-administration.md)). `GET /admin/shops` et `GET /admin/shops/{id}` (SUPPORT ou ADMIN) listent et montrent les boutiques avec l'historique des décisions ; `POST /admin/shops/{id}/moderation` (ADMIN, authentification récente, motif obligatoire) suspend, bannit ou réactive : la vitrine, le panier et les commandes sont fermés, le back-office du commerçant affiche un bandeau, rien n'est supprimé. `GET /admin/overview` (SUPPORT ou ADMIN) réunit les chiffres des modules de Commerce, gardés 5 minutes. Le journal (`GET /admin/audit`, `/admin/payments/audit`, `/admin/accounts/audit`, ADMIN) n'a pas de table centrale : chaque service lit les siens et l'application les fusionne par date. `POST /admin/accounts/search` (ADMIN, authentification récente) trouve un compte par son adresse exacte, journalise et borne les recherches.
- **Vue support** : `POST /admin/orders/search` et `GET /admin/orders/{shopId}/{orderId}` (Commerce, `SUPPORT` ou `ADMIN`, `Cache-Control: no-store`) retrouvent une commande sans rien modifier. La recherche est un `POST` pour que le numéro du client ne figure ni dans une adresse ni dans les journaux d'accès. Le téléphone est toujours masqué et chaque accès est journalisé. La passerelle envoie à Commerce `/admin/orders/**`, ainsi que `/admin/plans`, `/admin/reports`, `/admin/overview` et `/admin/audit`, réservés à la suite de l'administration. `SUPPORT` n'a aucune route d'écriture, ce que vérifie `AdminRoutesTest` dans chaque service.
- **Signalements et retrait de produits** : `POST /public/shops/{slug}/reports` (sans compte ; 5 par heure et par adresse ; toujours 202, que le signalement soit gardé ou non) alimente la file de l'administration, avec les signalements ouverts par la détection de mots à la mise en vente. `GET /admin/reports` (`SUPPORT` ou `ADMIN`), `POST /admin/reports/{id}/decision`, `…/{id}/erasure` et `POST /admin/reports/products/{shopId}/{productId}/restore` (`ADMIN`, authentification récente, motif, journal en ajout seul). Retirer un produit le repasse en brouillon : la vitrine, la recherche et le panier l'excluent, les commandes déjà passées restent.
- **Paiements vus par l'équipe** : `GET /admin/payments/**` (Paiements, `SUPPORT` ou `ADMIN`, lecture seule, `Cache-Control: no-store`) donne ce qui attend l'équipe (`summary`), les paiements, leur détail (`shops/{shopId}/transactions/{id}` : journal, reversement et essais, remboursement), les reversements, les remboursements et les virements vers Butiki. Listes en pages `{items, hasMore, limit, offset}`, 100 au plus ; sans boutique ni commande, les paiements couvrent 30 jours par défaut et 90 au plus, sauf les montants divergents, toujours listés. Le numéro du payeur n'apparaît que masqué et dans le détail ; aucune valeur chiffrée, empreinte ou clé n'est renvoyée.
- **Employés** ([ADR 0027](adr/0027-equipe-et-revocation-des-employes.md)) : le jeton d'un employé porte `shop_permissions` et dure 5 minutes. Une route `/shops/{shopId}/…` lui est fermée tant qu'elle n'est pas marquée `@StaffAccess` avec l'une de ses permissions, et l'offre de la boutique doit comprendre la fonction `TEAM` (403 `team.not-in-plan`). Retirer un employé périme ses jetons (`auth:tokens-stale:{accountId}`, 401 `auth.stale-token`) sans fermer ses sessions. `GET /me/shops` liste les boutiques d'un compte et `POST /auth/shop` passe de l'une à l'autre.
- **Invitations d'employés** : `POST /shops/{shopId}/team-invitations` (Commerce, qui vérifie `TEAM` et donne le plafond) appelle Identité hors transaction, avec le secret entre services et le jeton du propriétaire. La passerelle envoie `/shops/*/team/**` (liste, renvoi, annulation, profil, retrait) à Identité, donc on retire un employé même sans offre. Le jeton d'invitation est gardé en empreinte, sert une fois et expire après 7 jours ; le compte qui accepte doit avoir vérifié l'adresse ou le numéro invité. Inviter, renvoyer, changer un profil et retirer demandent une authentification de moins de 10 minutes. Limites : 10 envois par heure et par boutique, 3 renvois par invitation à 60 secondes d'écart, lectures d'un lien par adresse IP et essais d'acceptation par compte.
- **Passerelle** : rejette un jeton mal signé ou expiré (401 `auth.invalid-token`) et un jeton dont la session a été fermée (401 `auth.revoked`), d'après la liste `auth:revoked-session:{sid}` tenue dans Valkey par Identité. Une requête sans jeton passe : le service décide. Les chemins de connexion et de renouvellement, nommés un par un dans `unchecked-paths`, ignorent le jeton ; un nouveau chemin sous `/auth` est vérifié tant qu'il n'y est pas ajouté.
- **Services** : chacun dépend du module `services/security` et revérifie la signature avec la clé publique (JWKS mis en cache), sans appeler Identité. Tout est fermé par défaut ; les chemins publics sont listés dans `butiki.security.public-paths`, ceux où le jeton est facultatif dans `butiki.security.optional-auth-paths`. Les rôles du jeton s'utilisent avec `@PreAuthorize`, l'appartenance à une boutique avec `@shopAccess.canManage(#shopId)`.
- Les services ne sont joignables que par la passerelle : la liste des sessions fermées n'est consultée qu'à cet endroit.
- **Appels entre services** : sous `/internal/**`, que la passerelle ne route pas. L'appelant envoie le secret partagé `X-Internal-Token` (`INTERNAL_TOKEN`, le même partout) et retransmet le jeton de l'utilisateur : le service appelé agit pour le compte de ce jeton, jamais pour un compte passé en paramètre. Exemple : à la création d'une boutique, Commerce demande à Identité d'en faire le créateur propriétaire (au plus 3 boutiques par compte) ; si Identité refuse ou ne répond pas, la boutique n'est pas créée. Le front appelle ensuite `/auth/refresh` pour obtenir un jeton de sa boutique.
- **CSRF** : en plus des cookies `SameSite=Lax`, chaque POST, PUT, PATCH et DELETE venu d'un navigateur doit recopier le cookie `XSRF-TOKEN` dans l'en-tête `X-XSRF-TOKEN` (double envoi, rien n'est stocké côté serveur), connexion comprise. Le client `@butiki/api-client` s'en charge et demande le cookie à `GET /auth/csrf` s'il manque. Sans jeton : 403 `auth.csrf`. Dispensés : les appels avec `Authorization: Bearer` (jamais ajouté par un navigateur), les chemins à jeton facultatif tant que le cookie `butiki_access` n'est pas envoyé (un invité n'a pas de session à emprunter) et les webhooks (`butiki.security.csrf.ignored-paths`), signés par le prestataire.

## Images

1. Le back-office demande une URL d'envoi (`POST /shops/{id}/media`) : type et taille sont vérifiés (JPEG, PNG, WebP, 10 Mo).
2. Le navigateur envoie le fichier **directement à Garage** avec cette URL signée (10 min, type et taille imposés) : il ne passe pas par Commerce.
3. `POST /shops/{id}/media/{mediaId}/complete` vérifie l'arrivée du fichier et lance le traitement en arrière-plan (2 images à la fois au plus).
4. Le traitement lit les dimensions avant de décoder (refus des « bombes de décompression »), écrit une version WebP par largeur (320, 640, 1080, 1600) sous `…/v<version>/<largeur>.webp` avec `Cache-Control: immutable`, puis passe le média à `READY`. L'API renvoie un `srcset` prêt à l'emploi.
5. La photo d'origine, qui garde la position GPS et les autres métadonnées de l'appareil, est effacée dès que le média est prêt (ou refusé). Une purge quotidienne efface celles qui restent depuis plus de 24 h.

Une boutique n'enregistre que ses propres images : le logo, la bannière et les photos de produit doivent commencer par `MEDIA_PUBLIC_URL/shops/{shopId}/media/`. Une adresse enregistrée avant cette règle reste acceptée tant qu'elle n'est pas modifiée et s'affiche comme avant. Le serveur de la vitrine n'appelle, pour l'icône de l'application installée, que les adresses sous `MEDIA_PUBLIC_URL`, sans suivre de redirection et dans la limite de 2 Mo.

Les **publicités** d'une boutique (`/shops/{id}/ads`, réservées au propriétaire) ne prennent que l'identifiant d'un média prêt de la boutique : le module des médias fournit les adresses, le catalogue vérifie la catégorie ou le produit visé. La lecture publique (`/public/shops/{slug}/ads`) ne rend que ce qui est affiché et pas terminé dans le fuseau du pays ; une cible disparue ou retirée de la vente renvoie à tous les produits. La purge des originaux ne touche pas les tailles générées.

## Import de produits (CSV)

Réservé au propriétaire de la boutique, pour les offres qui incluent l'import (`plans.csv_import`, lu par le catalogue via `PlanLimits` ; pendant l'essai, pas d'import). Sinon : 403 `plan.feature-unavailable`.

- `POST /shops/{id}/products/import` (multipart, 2 Mo et 2 000 lignes au plus ; `?dryRun=true` pour simuler) et `GET …/import/template.csv`.
- Le fichier est lu en mémoire avec ses bornes (UTF-8 avec ou sans BOM, `;` ou `,` deviné sur l'en-tête, 30 colonnes, 5 000 caractères par cellule), puis vérifié ligne par ligne sans toucher à la base. Les lignes d'un même SKU forment un produit (une ligne par variante : colonnes option et valeur).
- La **référence (SKU)** rattache la ligne au produit (`products.sku`, unique par boutique sans tenir compte de la casse) : un SKU connu est mis à jour, un nouveau est créé en brouillon. Réimporter le même fichier ne change rien. Le fichier ne parle ni du statut, ni du prix barré (ni des photos, sauf si la colonne `image` est remplie) : un produit existant les garde, et une cellule vide laisse la valeur existante.
- Les prix sont lus dans la devise de la boutique, avec ses décimales (`Country.currencyExponent`) ; `,` et `.` sont acceptés. Une cellule qui commencerait par `= + - @` est refusée (injection de formule dans un tableur) ; le modèle téléchargeable neutralise ces caractères à l'écriture.
- Le plafond de produits de l'offre est vérifié avant toute écriture : 409 `catalog.quota-reached` avec `remaining` (produits encore acceptés) et `requested`.
- L'import réel écrit par groupes de 100 produits, une transaction chacun : un groupe en échec n'écrit rien, les autres restent, et rejouer le fichier les retrouve par leur SKU. Chaque produit écrit publie son événement habituel.
- **Images** : la colonne `image` accepte une ou plusieurs adresses publiques (séparées par `|` ou des espaces ; 8 par produit, 200 par fichier). Elles sont téléchargées par Commerce, hors transaction, puis stockées par le module des médias (mêmes types, mêmes tailles que l'envoi manuel, traitement immédiat) ; elles remplacent les photos du produit. Un échec n'empêche pas l'import du produit : avertissement par ligne `image-blocked`, `image-too-large`, `image-unreachable`, `image-invalid` ou `image-limit`, sans détail du réseau. La simulation (`dryRun`) ne télécharge rien : elle vérifie seulement la forme des adresses.
- **Défense SSRF** : https seulement (`http` si `butiki.import.images.allow-http`), ports 80 et 443, pas d'identifiants dans l'adresse, domaines limités à `allowed-domains` s'il est renseigné. Le nom est résolu par Commerce et chaque adresse obtenue doit être publique (refusés : boucle locale, réseaux privés, lien-local dont les métadonnées des clouds, CGNAT, multicast, réservé, IPv6 ULA et lien-local, IPv4 cachée dans de l'IPv6) ; la connexion se fait sur l'adresse vérifiée, sans seconde résolution (pas de « DNS rebinding »). Les redirections (3 au plus) sont suivies à la main avec la même vérification à chaque saut. La taille (5 Mo) est comptée sur les octets lus, jamais sur `Content-Length` ; délais de connexion (3 s), de lecture (5 s) et total (15 s) ; 4 téléchargements simultanés au plus. Le type se lit dans les octets (JPEG, PNG, WebP), jamais dans l'extension. Réglages : `butiki.import.images.*` (`enabled`, `allow-http`, `allowed-domains`, `max-bytes`, `connect-timeout`, `read-timeout`, `total-timeout`, `max-redirects`, `max-per-product`, `max-per-import`, `concurrency`, `ports`).

## Factures

Une facture est émise dans la transaction qui règle l'échéance : numéro `BTK-<année>-<6 chiffres>` pris sur un compteur verrouillé jusqu'à la validation (pas de trou ; une émission annulée rend son numéro), ligne en ajout seul (instantané du vendeur, du client et des lignes) et événement `commerce.subscription.invoice-issued`. Les frais de paiement forment une ligne à part. Un double paiement d'une échéance donne sa propre facture (« une période payée d'avance », sans période), identifiée par le paiement ; une facture n'est jamais émise pour un montant nul. Le PDF (OpenPDF, police embarquée) s'écrit juste après la validation dans le compartiment privé `butiki-invoices` ; la clé, l'empreinte SHA-256 et la taille ne se posent qu'une fois. Si Garage est en panne, une tâche (toutes les 5 min) refait le PDF à partir de l'instantané. Le téléchargement (`GET /shops/{id}/invoices/{id}/pdf`, propriétaire seulement) passe par Commerce, qui vérifie l'accès puis renvoie le PDF : le compartiment n'est jamais joignable depuis Internet.

## Cache

Commerce garde dans Valkey (cache-aside, `@Cacheable`) la fiche d'un produit et la configuration d'une boutique.

- Clés `commerce:<cache>::<boutique>:<id>` : la boutique fait partie de la clé, une valeur ne peut pas passer d'une boutique à l'autre.
- Invalidation par événement **après le commit** (`ProductChanged`, `ShopChanged`) ; TTL de 10 min en filet de sécurité.
- Taux de hit : métrique `cache.gets{result=hit|miss}`.

## Site public

`apps/landing` (présentation, tarifs, exemples, aide, textes légaux) est exporté en pages statiques (`next build`, dossier `out/`), à servir sur le domaine principal. Français à la racine, anglais sous `/en/`. Les adresses du site et du back-office sont fixées au build (`apps/landing/.env.example`).

## Vitrine

- **Résolution** : `apps/vitrine/proxy.ts` lit le sous-domaine (`chez-awa.butiki.ci`, en développement `chez-awa.localhost:3000`) et réécrit la requête vers `/boutique/chez-awa/…` ; l'adresse vue par le client ne change pas.
- **Domaine personnalisé** (offres Pro et Business, fonction `CUSTOM_DOMAIN`) : le commerçant achète son domaine et le pointe vers le serveur ; Caddy obtient le certificat à la demande, avec l'accord de Commerce (domaine prouvé, boutique publiée, offre valable). Un hôte qui n'est pas de la plateforme est résolu par `GET /public/domains/{host}` (cache mémoire borné du proxy, 60 s) ; inconnu, il reçoit 404. Le domaine principal est l'adresse canonique, le second renvoie vers lui (308) ; offre perdue, 302 vers le sous-domaine, qui reste toujours ouvert. La propriété (TXT) et l'adresse (CNAME ou A/AAAA) sont recontrôlées chaque jour : en échec, le domaine reste servi 7 jours puis est désactivé. Ces domaines ne passent pas par le CDN.
- **Données** : le serveur Next appelle l'API publique de Commerce (`/public/shops/{slug}`, `/public/shops/{slug}/products`), sans jeton, à travers la passerelle. Seules les boutiques en ligne exposent leurs produits en vente.
- **Pays et langue** : la boutique chargée donne son pays ; la langue, la devise et le format des numéros en découlent, requête par requête (aucun état global côté serveur, plusieurs boutiques sont rendues en même temps).
- **Rendu** : côté serveur, puis gardé (ISR) : régénéré au plus tard toutes les 60 s, ou tout de suite après un changement. Commerce appelle alors `POST /api/revalidate` de la vitrine (secret partagé), qui invalide le tag `shop:<slug>`.
- **Recherche** : plein texte PostgreSQL (`tsvector` sur nom et description, sans accents) et trigrammes (`pg_trgm`) sur le nom pour les fautes de frappe ; chaque mot vaut aussi comme début de mot.
- **Recherche avancée** (offres Pro et Business : fonction `ADVANCED_SEARCH` du catalogue des offres, `butiki.search.plans` en repli) : `GET /public/shops/{slug}/products/search`, `…/suggest` et `…/facets`. Texte, filtres (catégorie, prix, stock, option de variante), tris (pertinence, prix, nouveautés), curseur opaque sur `(clé du tri, id)`, surlignage facultatif en morceaux (jamais de HTML). Choix en trois lignes : la configuration `simple` avec `unaccent` (index existants) convient à des boutiques qui écrivent en français comme en anglais, sans racinisation propre à une langue ; `pg_trgm` (`word_similarity`) rattrape les fautes de frappe légères et les mots partiels ; le classement additionne rang plein texte (nom > description), proximité du nom et bonus quand le nom commence par la requête. Les autres offres gardent `/products?q=` (403 `search.not-included`). Limite de débit par adresse IP et boutique (60 recherches, 120 suggestions par minute, compteurs Valkey, `X-Client-Ip`) ; suggestions gardées 60 s dans Valkey, clé `commerce:suggest:<shop>:<version>:<préfixe>`, la version de la boutique est incrémentée à chaque `ProductChanged`. La vitrine charge le code des suggestions à la première frappe ; le navigateur passe par la route `/recherche/suggestions`.
- **Panier** : gardé dans le navigateur (`localStorage`, utilisable hors connexion) et dans Valkey (1 jour après le dernier usage), sous un identifiant tiré au hasard par le navigateur. Les produits inconnus ne sont pas enregistrés et les nouveaux paniers sont limités par adresse IP. Commerce recalcule prix et stock à chaque changement ; `POST …/validate` revérifie tout avant la commande (409 avec la ligne à corriger).
- **Budget de performance** (bloquant en CI, Lighthouse en mobile et 3G lent simulés, sur une boutique de démonstration `apps/vitrine/perf`) : JS initial < 150 Ko compressé, < 300 Ko hors images, premier affichage < 3 s. Polices système, images en `srcset` et chargement différé ; les composants client reçoivent leurs textes déjà traduits (pas de bibliothèque de traduction dans le navigateur).
- **Thème** : couleur et arrondis du modèle en variables CSS (`--shop-color`, `--shop-radius`).

## Organisation du dépôt

```
apps/        landing, backoffice, vitrine, admin
packages/ui  design system partagé (@butiki/ui)
packages/i18n  textes fr/en (@butiki/i18n)
services/    gateway, identity, commerce, payments, notifications ; observability, security et messaging (communs)
infra/       compose de développement (dont Prometheus, Loki, Tempo, Grafana), déploiement
contracts/   OpenAPI et schémas d'événements
docs/        ce document, ADR, design system, marque
```

## Notifications

Deux étages ([ADR 0020](adr/0020-envois-de-notifications-suivis-en-base.md)) : les consommateurs RabbitMQ écrivent en base (contact de la commande, messages à envoyer), puis un répartiteur planifié, toutes les 2 s, réserve un lot (`FOR UPDATE SKIP LOCKED`), envoie hors transaction et note le résultat. Échec passager : nouvel essai après 30 s, 2 min, 10 min, 30 min (5 essais). Échec définitif ou essais épuisés : e-mail de repli s'il existe, sinon `FAILED`. Rien n'est envoyé 24 h après la demande.

Le fournisseur SMS se choisit par pays (`butiki.sms.routes.<pays>`, sinon `butiki.sms.default`). Orange CI est écrit mais désactivé tant qu'il n'y a pas de clé ([prestataires](prestataires.md)). Les gabarits fr et en sont dans `notifications/messages_<langue>.properties` ; la langue et la devise sont celles de la boutique. Par défaut ([ADR 0022](adr/0022-demarrer-sur-un-seul-serveur.md)), le client reçoit au plus deux SMS par commande : l'accusé de réception avec le lien de suivi, puis l'expédition (ou la mise à disposition en boutique) ou l'annulation. Le commerçant est alerté par e-mail si son adresse figure dans l'événement, sinon par SMS. Avec `butiki.notifications.reduced-sms=false`, un SMS part à chaque changement de statut et l'alerte du commerçant par SMS. Les OTP restent synchrones dans Identité.
