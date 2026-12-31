# Prestataires externes

Choix : Wave par Jèko, Butiki fournisseur de services ([ADR 0021](adr/0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md), sous réserve de l'accord de Jèko ; remplace l'[ADR 0013](adr/0013-butiki-n-encaisse-jamais-chaque-commercant-recoit.md) pour Wave), Paystack pour la carte ([ADR 0016](adr/0016-paystack-pour-le-paiement-par-carte.md)), Orange pour les SMS ([ADR 0017](adr/0017-api-sms-d-orange-cote-d-ivoire.md)).

## Par pays

Les prestataires dépendent du pays de la boutique ([ADR 0018](adr/0018-butiki-couvre-les-pays-ou-wave-fonctionne.md)). Un pays n'est proposé à l'inscription qu'une fois cette ligne vérifiée.

| Pays          | Wave                                                                   | Carte                                                                 | SMS                                                             |
| ------------- | ---------------------------------------------------------------------- | --------------------------------------------------------------------- | --------------------------------------------------------------- |
| Côte d'Ivoire | Wave via Jèko, compte Wave du commerçant, XOF                          | Paystack                                                              | Orange Côte d'Ivoire                                            |
| Autres pays   | Wave via Jèko, dans sa devise (à confirmer avec Jèko pour chaque pays) | non proposée tant qu'aucun prestataire n'y ouvre de comptes marchands | à choisir (Orange local ou agrégateur) ; sinon e-mail et Google |

Le choix se fait par configuration (pays → implémentation de `FournisseurCarte` ou de `FournisseurSms`), sans changer le code.

## Clés de test

Jamais dans le dépôt. En local, dans `infra/dev/.env` (ignoré par Git, variables listées dans `.env.example`) ; sur les serveurs, chiffrées avec SOPS et age. Les clés des commerçants sont chiffrées en base et ne sont jamais réaffichées.

## Webhooks

Règle commune : lire le corps **brut** avant tout parsing, comparer la signature en temps constant, puis **vérifier le statut par l'API** avant d'enregistrer le paiement une seule fois (idempotence sur l'identifiant de la commande).

|              | Wave direct (abandonné, voir l'[ADR 0021](adr/0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md)) | Paystack                                              |
| ------------ | ------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------- |
| Création     | `POST https://api.wave.com/v1/checkout/sessions`                                                              | `POST https://api.paystack.co/transaction/initialize` |
| En-tête      | `Wave-Signature: t=<horodatage>,v1=<signature>`                                                               | `x-paystack-signature`                                |
| Signature    | HMAC-SHA256 de `horodatage + corps`, clé = secret du webhook                                                  | HMAC-SHA512 du corps, clé = clé secrète               |
| Contrôle     | rejeter si l'horodatage a plus de 5 minutes                                                                   | pas d'horodatage : vérifier le statut                 |
| Vérification | `GET /v1/checkout/sessions/{id}`                                                                              | `GET /transaction/verify/{reference}`                 |

Points à confirmer à l'ouverture des comptes : le secret du webhook Wave est remis par Wave à l'enregistrement de l'URL (offre requise pour recevoir les webhooks) ; Paystack propose aussi une signature plus récente (`Paystack-Signature`, avec horodatage) qu'on préférera si elle est disponible.

Documentation : [Wave Checkout](https://docs.wave.com/checkout), [Wave webhooks](https://docs.wave.com/webhook), [Paystack webhooks](https://paystack.com/docs/v2/developer-tools/integration/webhooks), [Orange SMS Côte d'Ivoire](https://developer.orange.com/apis/sms-ci), [libphonenumber](https://github.com/google/libphonenumber).

## Jèko

Le service Paiements parle à l'API Partner de Jèko ([documentation](https://developer.jeko.africa)). Clé société : `JEKO_API_KEY_ID`, `JEKO_API_KEY`. Chaque marchand a son propre secret de signature des webhooks, donné à l'abonnement et gardé chiffré ; son adresse de webhook est `JEKO_WEBHOOK_URL/{boutique}`. `JEKO_FEE_CATALOG_ID` désigne le catalogue de frais de la Côte d'Ivoire : vide, l'inscription est indisponible. En dehors du développement, l'adresse ne peut être que `https://api.jeko.africa` ; un faux Jèko demande `JEKO_SIMULATOR=true` et `JEKO_BASE_URL` (et `JEKO_SIMULATOR=true` pour la vitrine, qui sinon refuse une page de paiement sur `localhost`). Les clés créées chez les marchands sont chiffrées en base avec `PAYMENTS_SECRETS_KEY` (obligatoire au démarrage, comme `PAYMENTS_HASH_KEY` pour l'empreinte des numéros).

Un webhook dont la signature est refusée (401) n'est pas gardé. Accepté, il est mis en file (un même corps une seule fois) puis traité à part : il ne fait que déclencher la relecture du statut chez Jèko. Après quelques essais sans résultat, les lectures planifiées prennent le relais.

La demande de paiement est créée à la réception de `commerce.order.awaiting-payment`, avec une référence unique par essai. Restée sans réponse, elle est renvoyée avec la même référence. Son statut est relu toutes les 20 s pendant 5 min puis chaque minute, jusqu'à une minute avant la fin de la réservation du stock, puis encore pendant un peu plus d'une journée (paiement tardif). La vitrine le lit par `GET /payments/public/{paymentToken}` (`PAYMENT_LINK_KEY`, la même clé que Commerce) et réessaie par `POST …/attempts` ; le client revient de Jèko sur `https://<boutique>/paiement/{paymentToken}`. Cette page ne se fie pas à l'adresse de retour et n'ouvre qu'une page de paiement en HTTPS sur `jeko.africa` ou `wave.com`.

Limite de Jèko : 500 appels par minute et 1 000 par cinq minutes, pour toute l'entreprise. Paiements reste dessous (`PAYMENTS_INSTANCES` partage la limite) et suspend ses appels 15 minutes après un 429.

### Compte Jèko de Butiki (abonnements)

Les abonnements des commerçants sont encaissés sur un compte marchand Jèko **de Butiki**, ouvert à la main au nom de la société (vérification KYB), un par pays ([ADR 0023](adr/0023-abonnement-des-commercants.md)). À confirmer avec Jèko : ouverture sous le programme Service Provider ou compte à part, et encaissement de commerçants d'autres pays de la même devise.

Ce compte n'est jamais en base : variables chiffrées (SOPS) par pays, lues sous `butiki.payments.platform.<pays>`.

| Variable (exemple pour la Côte d'Ivoire)          | Rôle                                                           |
| ------------------------------------------------- | -------------------------------------------------------------- |
| `JEKO_PLATFORM_CI_KEY_ID`, `JEKO_PLATFORM_CI_KEY` | clé du magasin de Butiki                                       |
| `JEKO_PLATFORM_CI_STORE_ID`                       | magasin qui encaisse                                           |
| `JEKO_PLATFORM_CI_WEBHOOK_SECRET`                 | signature des webhooks reçus sur `/webhooks/jeko/platform/CI`  |
| `BUTIKI_WAVE_CI`                                  | numéro Wave de Butiki, seule destination du virement quotidien |
| `RENEWAL_LINK_KEY` (Commerce, commune aux pays)   | signature des liens de renouvellement                          |

Un pays sans ces variables ne peut pas payer d'abonnement en ligne. Hors faux Jèko, un pays à moitié renseigné (ou dont la devise n'est pas celle du pays) empêche le démarrage de Paiements. Les webhooks de ce compte arrivent sur `/webhooks/jeko/platform/<pays>` ; l'adresse de retour du commerçant est `SUBSCRIPTION_RETURN_URL` (HTTPS, avec `{token}`). Le faux Jèko crée au démarrage le magasin de Butiki (valeurs de `infra/dev/.env.example`). Le numéro de destination ne se change que par un déploiement : le nouveau contact Wave n'est créé qu'après 24 h de retenue, avec une alerte. Faute de réponse de Jèko, on compte les appels de ce compte dans la même limite que ceux des commerçants. Le virement quotidien (heure locale du pays) coûte 1,5 % de frais Jèko, déjà compris dans les frais payés par le commerçant. Réglages : `butiki.payments.platform-payout.run-at` (heure locale, 01:00), `max-amount` (2 000 000, un total plus grand est découpé) et `zones` (fuseaux, déjà connus pour les pays Wave).

### Factures d'abonnement

Les PDF sont rangés dans le compartiment Garage **privé** `butiki-invoices`, avec une clé S3 propre à Commerce (`S3_INVOICES_ACCESS_KEY`, `S3_INVOICES_SECRET_KEY`, `S3_INVOICES_BUCKET`), distincte de celle des images. Garage ne permet pas de retirer le droit de suppression d'une clé qui peut écrire : le code ne supprime jamais, et la sauvegarde quotidienne hors serveur doit inclure ce compartiment avec celui des images.

Les mentions du vendeur sont des variables : `INVOICE_SELLER_NAME`, `INVOICE_SELLER_ADDRESS`, `INVOICE_SELLER_RCCM`, `INVOICE_SELLER_NCC`, `INVOICE_SELLER_VAT_NOTE` (régime de TVA, prix TTC ou HT). Tant qu'elles valent « à compléter », Commerce refuse de démarrer, sauf `INVOICE_SELLER_PLACEHOLDER_ALLOWED=true` (développement seulement : la facture porte alors « à compléter »). Elles sont à valider avec un comptable avant la première vraie facture.

## SMS : routes et Orange Côte d'Ivoire

Les SMS entrent dans le budget mensuel : par défaut deux au plus par commande (`NOTIFICATIONS_REDUCED_SMS`, [ADR 0022](adr/0022-demarrer-sur-un-seul-serveur.md)).

Le worker de notifications choisit le fournisseur d'après le pays du numéro : `butiki.sms.routes.<pays>` (ex. `CI: orange-ci`), sinon `butiki.sms.default` (`journal` en développement, `none` : pas de SMS, repli par e-mail). Une route vers un fournisseur désactivé empêche le démarrage.

L'adaptateur Orange CI est désactivé par défaut. Pour l'activer : `ORANGE_SMS_ENABLED=true`, `ORANGE_SMS_CLIENT_ID`, `ORANGE_SMS_CLIENT_SECRET`, `ORANGE_SMS_SENDER_ADDRESS` (numéro de l'offre, ex. `+2250000`), `ORANGE_SMS_SENDER` (nom d'expéditeur, alphanumérique, 11 caractères au plus), puis la route `CI: orange-ci`. À confirmer sur la console avec la première clé : débit de 5 SMS/s (limité par instance) et nom d'expéditeur validé.

## E-mail (SMTP)

En production (profil `prod`), `journal` est refusé au démarrage et il faut un serveur SMTP : une offre gratuite d'un service d'envoi suffit au démarrage (aucune API propre à un fournisseur n'est utilisée), avec un domaine expéditeur configuré (SPF, DKIM). Variables : `MAIL_PROVIDER=smtp` (sinon le worker de notifications écrit les e-mails dans ses journaux), `MAIL_FROM`, `SMTP_USERNAME`, `SMTP_PASSWORD`, et pour l'hôte et le port `MAIL_HOST` et `MAIL_PORT` (Notifications) ainsi que `SMTP_HOST` et `SMTP_PORT` (Identité). Si le serveur exige STARTTLS : `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true`.

En développement, avec `journal`, les e-mails ne partent pas : ils sont écrits dans les journaux.

## Connexion Google

Client OAuth « Application Web » dans la console Google Cloud (écran de consentement en mode test : seuls les utilisateurs test déclarés peuvent se connecter). URI de redirection déclarés :

- `http://localhost:5174/api/auth/google/callback` (back-office, valeur par défaut de `GOOGLE_REDIRECT_URI`)
- `http://localhost:8080/auth/google/callback` (passerelle en direct)

La connexion se commence sur le même hôte que celui de l'URI de redirection : un cookie posé au départ est exigé au retour.

`GOOGLE_CLIENT_ID` et `GOOGLE_CLIENT_SECRET` vont dans `infra/dev/.env`. Sans `GOOGLE_CLIENT_ID`, la connexion Google est désactivée (`auth_error=google.unavailable`).
