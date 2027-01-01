# Données : migrations et conventions

Ces règles s'appliquent à toutes les bases de Butiki. Elles découlent des ADR [0003](adr/0003-services-spring-boot-par-domaine-trois-deployables.md), [0004](adr/0004-multi-locataire-par-shop-id-et-row.md) et [0005](adr/0005-postgresql-comme-base-principale.md).

## Une base par service, un schéma par module

| Service       | Base            | Schémas                                      | Historique Flyway                     |
| ------------- | --------------- | -------------------------------------------- | ------------------------------------- |
| Identité      | `identity`      | `identity`                                   | `identity.flyway_schema_history`      |
| Commerce      | `commerce`      | `shop`, `catalog`, `orders`, `subscriptions` | un par schéma                         |
| Paiements     | `payments`      | `payments`                                   | `payments.flyway_schema_history`      |
| Notifications | `notifications` | `notifications`                              | `notifications.flyway_schema_history` |

- Un service ne se connecte qu'à sa base, avec son propre utilisateur (`infra/dev/postgres/init-databases.sh`).
- Dans Commerce, chaque module a son schéma **et son historique Flyway** (`ModuleMigrations`). Un module ne lit jamais les tables d'un autre : il passe par son API ou par des événements. Il peut ainsi devenir un service en emportant ses migrations.

## Migrations Flyway

- Emplacement : `src/main/resources/db/migration/` (Commerce : `db/migration/<module>/` dans le module concerné).
- Nom : `V<numéro>__<description_en_snake_case>.sql`, numéros entiers qui se suivent (`V1__baseline.sql`, `V2__create_accounts.sql`).
- **Une migration fusionnée dans `main` n'est plus jamais modifiée** : on corrige par une nouvelle migration.
- **Expand / contract** : une migration reste compatible avec la version précédente du code (ajout de colonne nullable, puis remplissage, puis contrainte dans une version suivante). Jamais de renommage ou de suppression dans la même livraison que le code qui cesse de l'utiliser.
- `V1__baseline.sql` crée la fonction `<schéma>.set_updated_at()`, utilisée par le déclencheur de chaque table.
- Les migrations sont testées par Testcontainers (PostgreSQL 16, comme en production) : `./mvnw verify`.

## Nommage

| Objet         | Règle                                | Exemple                        |
| ------------- | ------------------------------------ | ------------------------------ |
| Table         | `snake_case`, au pluriel, en anglais | `products`, `order_lines`      |
| Colonne       | `snake_case`, au singulier           | `unit_price`, `shop_id`        |
| Clé primaire  | `pk_<table>`                         | `pk_products`                  |
| Clé étrangère | `fk_<table>_<table_référencée>`      | `fk_order_lines_orders`        |
| Unicité       | `uq_<table>_<colonnes>`              | `uq_accounts_phone`            |
| Index         | `ix_<table>_<colonnes>`              | `ix_orders_shop_id_created_at` |
| Contrôle      | `ck_<table>_<règle>`                 | `ck_products_price_positive`   |
| Déclencheur   | `trg_<table>_<rôle>`                 | `trg_products_updated_at`      |
| Politique RLS | `pol_<table>_<rôle>`                 | `pol_products_isolation`       |

Le code (entités, API) est en anglais ; les commentaires SQL (`COMMENT ON`) et la documentation sont en français.

## Multi-locataire : `shop_id` partout

- **Toute table métier porte `shop_id uuid NOT NULL`**, sauf les tables qui n'appartiennent à aucune boutique (comptes d'Identité, offres d'abonnement de la plateforme).
- **`shop_id` est en tête de la clé primaire et de chaque index** : `PRIMARY KEY (shop_id, id)`, `INDEX (shop_id, created_at)`. Les clés étrangères incluent `shop_id`, ce qui interdit de relier une ligne à une ligne d'une autre boutique. Cela prépare aussi le partitionnement par `shop_id` (sharding, B.8).
- Le filtrage est imposé deux fois, par deux mécanismes indépendants (module `commerce/tenancy`) :
  - **filtre Hibernate** `shop`, actif dans toutes les sessions : une entité de boutique porte `@Filter(name = ShopFilter.NAME)` et chaque requête reçoit `shop_id = :shopId`, y compris `findById` ;
  - **Row-Level Security** : `ENABLE` et `FORCE ROW LEVEL SECURITY` (sinon le propriétaire de la table, qui est l'utilisateur de l'application, n'y serait pas soumis), politique `USING (shop_id = <schéma>.current_shop_id()) WITH CHECK (…)`.
- La **boutique courante** (`ShopContext`) est posée pour chaque route `/shops/{shopId}/…` après vérification du jeton (403 `auth.forbidden` sinon), ou par le code avec `ShopContext.run(shopId, …)`. Au début de chaque transaction, `set_config('app.shop_id', …, true)` la transmet à PostgreSQL pour la durée de la transaction seulement.
- **Sans boutique courante, rien ne passe** : Hibernate lève `NoShopSelectedException`, PostgreSQL ne renvoie aucune ligne et refuse toute écriture.
- **Notifications** : `outgoing_messages`, `order_contacts`, `merchant_contacts` et `processed_events` n'ont pas de RLS (worker transversal sans API, comme l'outbox) ; `shop_id` reste en tête des clés primaires. L'index du répartiteur sur `(status, next_attempt_at)` est l'exception à « `shop_id` en tête de chaque index ». Dans `outgoing_messages`, numéro, adresse de repli et variables sont effacés à l'état final ; on garde une empreinte HMAC et un repère masqué. Le texte rendu n'est jamais stocké. Purge : messages 90 j, contacts (clients et commerçants) 90 j, marques de dédoublonnage 30 j.
- **Paiements** n'a pas de RLS non plus (tâches transversales, comme la relecture des vérifications d'identité) : `shop_id` en tête des clés et filtré par chaque requête (`MerchantAccountStoreTest`). Les index de ses tâches transversales ne commencent pas par `shop_id`. `webhook_inbox` ne garde que des webhooks à signature vérifiée, dont le corps peut contenir le numéro du payeur : purge à 30 j. Dans `payments`, le numéro chiffré du payeur est effacé après 90 j, puis son empreinte et son repère masqué après 3 ans (`butiki.privacy.payer-trace-retention`).
- **Signaux de risque** (Paiements, V13) : `risk_observations` (un fait vu dans les événements, 90 j), `risk_signals` (une règle déclenchée par sujet, unique par `(shop_id, subject_id, rule)`, compteurs seulement dans `details`, 1 an), `risk_cases` (dossier d'une commande ou d'une boutique : score, palier LOG 30 / MERCHANT 60 / REVIEW 80, statut, 3 ans), `risk_decisions` (notes et décisions de l'équipe, en ajout seul, sans clé étrangère ni purge, avec l'empreinte HMAC de l'adresse de l'auteur) et `risk_shop_stats` (médiane 30 j, nombre de payées, p99 des volumes quotidiens par devise, recalculés chaque nuit). Aucun numéro, nom ou adresse en clair : empreintes HMAC-SHA256 de `PAYMENTS_HASH_KEY` (numéro et nom) ; l'adresse arrive déjà hachée de Commerce. Les index par numéro, adresse ou payeur couvrent toutes les boutiques, c'est leur objet. Une tâche quotidienne (`butiki.risk.daily-cron`) recalcule les statistiques et purge selon `butiki.risk.*-retention`.
- **Retenue pour risque** (Paiements, V14, ajout seul) : `merchant_accounts.risk_hold_until` (reversements retenus jusqu'à cette date, distincte de `payouts_hold_until` du changement de numéro) ; sur `risk_cases`, `would_hold` (observation : le palier REVIEW aurait retenu), `hold_until` (retenue posée pour ce dossier) et `flagged_level` (plus haut palier déjà signalé au commerçant, pour n'alerter qu'une fois) ; `risk_decisions.action` accepte en plus `HOLD_PLACED` (acteur nul `00000000-...`, le moteur), `HOLD_RELEASED` et `HOLD_EXTENDED`. Rien de personnel n'y est ajouté.
- **Publicités** (Boutique, V9) : `shop.shop_ads` (bannières et emplacements) et `shop.shop_ad_settings` (bandeau, vente flash), sous RLS par `shop_id`. L'image est un média de la boutique, dont les adresses sont recopiées ; la cible est un type et un identifiant, jamais une adresse. Aucune donnée personnelle. Les lignes sont supprimées à l'effacement d'une boutique fermée.
- **Modération des boutiques** (Boutique, V6) : `shop.shops` gagne `moderation_status` (`ACTIVE` par défaut, `SUSPENDED`, `BANNED`), `moderated_at`, `moderation_reason` et `moderated_by` (identifiant interne du compte de l'équipe, jamais d'e-mail). Elle est orthogonale au statut de publication : lever une suspension rend la boutique à l'état où elle était, rien n'est supprimé. `shop.moderation_log` garde chaque décision en ajout seul (un déclencheur refuse `UPDATE` et `DELETE`), sous RLS par `shop_id` et sans clé étrangère. La liste d'administration lit toutes les boutiques par une seconde politique, en `SELECT` seulement, que la transaction active avec `app.platform_read = on` : elle ne donne aucun droit d'écriture. `shop.outbox_events` (sans RLS, comme les autres outbox) porte `commerce.shop.moderated`.
- **Domaines personnalisés** (Boutique, V8) : `shop.custom_domains`, deux au plus par boutique, sous RLS. Un domaine n'est unique que lorsqu'il est servi (`ACTIVE`, `FAILING`) : une demande non prouvée ne bloque personne. Avant de connaître la boutique, une politique `FOR SELECT` lit la seule ligne servie du domaine nommé par `app.domain_host` ; la tâche de contrôle parcourt la table avec `app.platform_read`, en lecture. Les lignes sont effacées avec les données de la boutique fermée.
- **Vue support** (Commandes, V17) : `orders.orders` gagne une politique de lecture seule activée par `app.platform_read = on`, qui ne donne aucun droit d'écriture. `orders.support_access_log` garde chaque recherche et chaque lecture de l'équipe (auteur, action, boutique, commande, empreinte HMAC des critères), en ajout seul et sans clé étrangère ; on y ajoute sans boutique courante et seule la plateforme le relit.
- **Décisions sur les transferts** (Paiements, V15) : `transfer_reviews` garde chaque vérification (`CHECK`, `NOT_SENT`) d'un reversement, d'un remboursement ou d'un virement vers Butiki au sort incertain, et chaque relance (`RETRY`) d'un virement vers Butiki : auteur, motif, référence examinée, réponse de Jèko (`observed`), empreinte HMAC de l'adresse. Ajout seul, sans clé étrangère ni purge ; `shop_id` est vide pour un virement vers Butiki seulement. La ligne est écrite dans la transaction de l'effet. `last_sent_at` (`payout_attempts`, `platform_payout_attempts`, `refunds`) date le dernier envoi d'un essai, renvois compris ([ADR 0026](adr/0026-deblocage-verifie-des-transferts-incertains.md)).
- **Fermeture du compte** (Paiements, V17) : `account_closures` suit chaque boutique fermée, avec ou sans compte. Le compte passe `CLOSED` (`closed_at`) une fois l'argent soldé : clés, secret des webhooks et numéros chiffrés sont effacés (`merchant_accounts`, `payout_number_changes`) ; l'empreinte et le numéro masqué du commerçant sont effacés trois ans après (`butiki.privacy.fingerprint-retention`). Le journal des changements garde les numéros masqués.
- **Abonnements** ([ADR 0023](adr/0023-abonnement-des-commercants.md)) : `plans`, `plan_prices` et `invoice_counters` sont des tables de plateforme sans `shop_id` ; `subscriptions.subscriptions` garde `shop_id` mais n'a pas de RLS (index parcouru par la tâche planifiée pour toutes les boutiques). `charges`, `invoices` et `subscription_events` sont sous RLS ; `invoices` et `subscription_events` sont en ajout seul (un déclencheur refuse `UPDATE` et `DELETE`, sauf l'écriture unique de la clé et de l'empreinte du PDF). `invoice_pdf_backlog` (factures dont le PDF reste à ranger, avec le nombre de reprises) n'a pas de RLS non plus : la tâche de rattrapage la parcourt pour toutes les boutiques. Un prix ne se modifie pas : un nouveau prix est une nouvelle ligne datée.
- **Changements d'offres** (Abonnements, V8) : `plan_changes` garde chaque prix ajouté et chaque mise en vente ou retrait (offre, action, avant, après, motif, identifiant du compte de l'équipe), en ajout seul, écrit dans la transaction du changement. Table de plateforme sans `shop_id`.
- **Catalogue des offres** : `subscriptions.plan_features` liste, offre par offre, les fonctions incluses (`CSV_IMPORT`, `ADVANCED_SEARCH`, `PROMO_CODES`, `WHATSAPP`, `CUSTOM_DOMAIN`, `PICKUP`, `ACCOUNTING`) ; les plafonds restent sur `plans` (`max_products`, `max_staff`). Les autres modules lisent le tout par `PlanLimits` (`includes(shopId, fonction)`), sans dépendre du module abonnements. La configuration `butiki.search.plans` ne sert plus que de repli quand le catalogue ne décrit pas la recherche avancée pour l'offre. Pro et Business sont créées inactives : elles n'apparaissent pas tant que le propriétaire n'ouvre pas leur vente.
- **Prix des offres** : Essentiel, Pro et Business ont un prix en XOF et en XAF (même montant : 5 000, 15 000 et 40 000 FCFA par mois). Aucun prix en base pour GNF, GMD, SLE et UGX tant que le propriétaire n'a pas décidé ; ordres de grandeur provisoires pour Essentiel, à valider : environ 70 000 GNF, 550 GMD (55 000 en unités mineures), 190 SLE (19 000 en unités mineures), 30 000 UGX. Pro et Business en proportion (x3 et x8).
- **Codes promo** : `orders.promo_codes` (code en majuscules unique par boutique, devise recopiée de la boutique, `used_count`) et `orders.promo_code_redemptions` (une ligne par commande qui a utilisé un code, avec `released_at` quand l'utilisation est rendue), toutes deux sous RLS. `orders.orders` gagne `discount_amount` et `promo_code`, et `ck_orders_amounts` devient `total_amount = subtotal_amount - discount_amount + delivery_amount`. Il n'y a pas de `CHECK (used_count <= max_uses)` : un paiement arrivé en retard reprend son utilisation sans revérifier le plafond. Un code qui a servi ne se supprime plus (clé étrangère) : il se désactive.
- **Clients de la boutique** : `orders.shop_customers` (nom, téléphone E.164, e-mail en minuscules, consentements SMS et e-mail datés, compteurs de commandes et total dépensé dans la devise de la boutique), `orders.customer_addresses` (adresses à domicile déjà utilisées, une ligne par adresse distincte avec son nombre d'usages), `orders.customer_account_links` (compte Identité du client connecté, sans clé étrangère : autre service) et `orders.customer_erasures` (journal des effacements, sans aucune donnée personnelle), toutes sous RLS. `orders.orders.shop_customer_id` rattache la commande à son client ; il reste vide pour les commandes antérieures, qu'aucune migration ne rattache. Un client est unique par téléphone et par e-mail dans une boutique (index uniques partiels) : à chaque commande il est retrouvé par son compte, puis son téléphone, puis son e-mail, sinon créé. Les compteurs se recalculent depuis les commandes (ni annulées ni remboursées) à chaque création, annulation, remboursement ou reprise de paiement. Le consentement SMS ne se donne qu'à la commande ; le commerçant peut seulement le retirer. La preuve est la date du changement, le canal (colonne SMS) et `sms_consent_version`, la version du libellé de la case que la vitrine a affichée (jamais le texte libre) ; elle n'est gardée que si le consentement est donné et part avec lui au retrait et à l'effacement. L'effacement à la demande (propriétaire seul) vide l'identité de la fiche, supprime adresses et lien de compte, et remplace dans les commandes le nom, le repère de livraison et le compte par rien, et le téléphone par `+99900000000` (valeur sans pays, qui respecte le format) : les commandes restent pour la comptabilité. Il exige une authentification récente, comme l'export, et il est refusé tant qu'une commande du client n'est pas terminée (ni livrée, ni annulée, ni remboursée). Les jetons de suivi de ses commandes sont supprimés et le service de notifications en est prévenu (`commerce.customer.erased`) : il annule les messages en attente et retire le numéro de ses contacts. Les commandes antérieures aux fiches, qui portent le même numéro, sont exportées et effacées avec la fiche. Le même numéro qui commande ensuite ouvre une nouvelle fiche. Les événements déjà publiés qui portent le nom et le téléphone sont purgés de l'outbox après 7 jours.
- **Export des données personnelles** : chaque service rend sa part à la personne connectée (`GET /me/export`, `/orders/mine/export`, `/payments/mine/export`), le navigateur assemble le fichier et rien n'est gardé. Authentification de moins de 10 minutes, second facteur s'il est activé, 5 exports par jour et avis au titulaire ; Commerce et Paiements demandent à Identité les contacts **vérifiés** et les boutiques possédées (`GET /internal/me/subject`), qui applique ces mêmes règles. Commerce prend les commandes du compte et les fiches au contact vérifié (le lien entre compte et fiche ne suffit pas) ; une commande trouvée par son seul numéro sort sans nom ni adresse. Pour chercher dans toutes les boutiques, des politiques `FOR SELECT` sur `orders.orders` et `orders.shop_customers` lisent `app.subject_account`, `app.subject_phone` et `app.subject_email`, posés par la seule classe `SubjectData` : elles ne donnent aucun droit d'écriture.
- **Outbox** : les événements publiés depuis plus de 7 jours sont supprimés par paquets toutes les heures (`butiki.outbox.retention`, `butiki.outbox.purge-interval`, `butiki.outbox.purge-batch-size`) ; un événement non publié n'est jamais supprimé.
- Une table sans boutique (comme l'annuaire public `shop.shop_slugs` ou les tables outbox, lues par le relais pour toutes les boutiques) se déclare dans `RowLevelSecurityTest`, qui vérifie toutes les autres.
- Une migration qui modifie des données de boutiques doit poser `app.shop_id` elle-même : la RLS s'applique aussi à Flyway.

## Identité : validation en deux étapes

- `identity.totp_credentials` : un secret TOTP par compte, chiffré (AES-256-GCM : nonce 12 octets, secret 20, étiquette 16, donc toujours 48 octets) avec la version de la clé qui l'a chiffré. `confirmed_at` vide = activation commencée (elle expire à `setup_expires_at`, 10 min). `last_used_step` retient le dernier pas de 30 s accepté : un code rejoué est refusé par une mise à jour conditionnelle.
- `identity.recovery_codes` : empreinte HMAC-SHA256 des 10 codes de secours (jamais le code), `used_at` renseigné quand il a servi. Un nouveau lot remplace l'ancien dans la même transaction.
- `identity.security_events` : journal en ajout seul (déclencheur : ni `UPDATE`, ni `DELETE` avant un an). Il garde le type d'événement, la session, le navigateur et une empreinte HMAC de l'adresse IP, jamais l'adresse. Une tâche nocturne supprime les lignes de plus d'un an (`butiki.privacy.security-event-retention`). Pas de clé étrangère vers `accounts` : le journal survit à la suppression d'un compte.
- `identity.sessions.amr` et `authenticated_at` : méthodes d'authentification de la session et date de la dernière. Lues à chaque émission de jetons : `amr` (`sms`, `email` ou `google`, puis `otp` ou `recovery` et `mfa` une fois le second facteur saisi) décide si la session est restreinte, `authenticated_at` donne le claim `auth_time` (`created_at` tant qu'elle est vide). Désactiver la validation retire `otp`, `recovery` et `mfa` de toutes les sessions du compte.
- `identity.sessions.revoked_reason` vaut `REVOKED_BY_USER` (V11) quand la personne déconnecte un appareil ; `identity.security_events` garde alors une ligne `SESSION_REVOKED` qui désigne la session fermée, avec le navigateur et l'empreinte de l'adresse de qui l'a demandé.
- `identity.platform_role_changes` : journal des changements de rôle de plateforme (qui, quel compte, ancien et nouveau rôle, empreinte HMAC de l'adresse). En ajout seul, sans purge : un déclencheur refuse tout `UPDATE` et tout `DELETE`, et il n'y a pas de clé étrangère, pour survivre à un compte supprimé.

- `identity.privacy_requests` (V10) : demandes de suppression de compte (`REQUESTED`, `RUNNING`, `BLOCKED`, `COMPLETED`, `CANCELLED`), avec les codes d'attente ou de refus et l'empreinte SHA-256 du lien d'annulation. Une seule demande en cours par compte, pas de clé étrangère : la ligne survit au compte. Le compte passe `ERASING` quand l'effacement a commencé (connexion fermée, sessions révoquées avec la raison `ACCOUNT_ERASED`). `identity.outbox_events` et `identity.processed_events` portent les messages échangés avec Commerce ; `identity.banned_contact_fingerprints` garde trois ans l'empreinte HMAC des contacts d'un commerçant banni, jamais le contact.
- `identity.account_consents` : consentement marketing d'un compte par canal (`SMS`, `EMAIL`), avec la date du dernier changement. Sans ligne, rien n'est consenti. Supprimé avec le compte.

## Identité : équipe d'une boutique

- `identity.shop_memberships.staff_profile` (`SELLER`, `ORDER_PREPARER`, `MANAGER`) : vide pour le propriétaire ; un employé sans profil n'a aucune permission. `shop_name` est une copie, pour le choix de boutique.
- `identity.shop_invitations` : seule l'empreinte SHA-256 du jeton est gardée ; l'e-mail ou le numéro invité n'est présent que tant que l'invitation est en attente, et il n'y en a qu'une par contact et par boutique. Le nom de l'invité est remplacé par `-` 30 jours après la fin de l'invitation (`butiki.privacy.invitation-name-retention`) ; une invitation expirée restée en attente passe alors `EXPIRED`. La fermeture de la boutique annule les invitations en attente (`CANCELLED`).
- Le lien d'invitation porte le jeton après `#` ; il n'est rendu au propriétaire qu'à la création et au renvoi. Un renvoi remplace l'empreinte.
- `identity.shop_team_events` : journal de l'équipe en ajout seul, sans nom ni contact.
- Identité n'a pas de RLS : chaque requête sur ces tables filtre sur `shop_id`.

## Types

| Donnée                 | Type                       | Règle                                                                                                                                                                                                                    |
| ---------------------- | -------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Identifiant            | `uuid`                     | UUID v7 généré par l'application (ordonné dans le temps, ne révèle pas le volume)                                                                                                                                        |
| **Montant**            | `bigint`                   | **En unités mineures de la devise** (exposant ISO 4217) : l'unité elle-même pour XOF, XAF, GNF et UGX, le centième pour GMD et SLE. Jamais de `float`, `double` ni `numeric` pour un montant. Colonne suffixée `_amount` |
| Devise                 | `char(3)`                  | Code ISO 4217, celle de la boutique, à côté de tout montant. Recopiée par le serveur, jamais prise du navigateur                                                                                                         |
| Pays                   | `char(2)`                  | Code ISO 3166-1 alpha-2 (`CI`, `SN`…), dans le référentiel `contracts/countries.json`                                                                                                                                    |
| Date et heure          | `timestamptz`              | Toujours avec fuseau ; stockée en UTC                                                                                                                                                                                    |
| Création, modification | `created_at`, `updated_at` | `timestamptz NOT NULL DEFAULT now()` ; `updated_at` mis à jour par `set_updated_at()`                                                                                                                                    |
| Statut                 | `text` + `CHECK`           | Valeurs en majuscules (`PENDING_PAYMENT`) ; pas de type `ENUM` PostgreSQL, difficile à faire évoluer                                                                                                                     |
| Téléphone              | `text`                     | Format E.164 (`+2250700000000`, `+221771234567`), validé avec les règles du pays                                                                                                                                         |
| Attributs libres       | `jsonb`                    | Seulement pour ce qui n'est pas interrogé (attributs de produit, B.5)                                                                                                                                                    |
| Version                | `bigint`                   | Colonne `version` pour le verrouillage optimiste (stock, B.7)                                                                                                                                                            |

## Pays de la boutique

Le pays est choisi à l'inscription et ne change plus ([ADR 0018](adr/0018-butiki-couvre-les-pays-ou-wave-fonctionne.md)) : il est stocké dans `shop.shops.country`. Les autres modules ne lisent pas cette table : ils obtiennent le pays et la devise par l'API du module boutique, et recopient la devise sur chaque ligne qui porte un montant.

## Modèle de table métier

```sql
CREATE TABLE catalog.products (
    shop_id          uuid        NOT NULL,
    id               uuid        NOT NULL,
    name             text        NOT NULL,
    unit_price_amount bigint     NOT NULL,
    currency         char(3)     NOT NULL,
    version          bigint      NOT NULL DEFAULT 0,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_products PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_products_price_positive CHECK (unit_price_amount >= 0)
);

CREATE TRIGGER trg_products_updated_at
    BEFORE UPDATE ON catalog.products
    FOR EACH ROW EXECUTE FUNCTION catalog.set_updated_at();
```
