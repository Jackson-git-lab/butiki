# Passer de la maquette au produit

Ce guide relie la maquette validée (`packages/ui/playground`) au produit à développer. Il s'adresse au développeur du back-end Spring Boot et des applications React. L'architecture technique elle-même est fixée par le cahier des charges (v1.3, parties B.3 à B.11) : ce document ne la redéfinit pas, il dit **ce que chaque écran attend du serveur**.

Créateur et développeur : Koffi Koffi Jacques-son ([GitHub](https://github.com/Jackson-git-lab), koffijackson21@gmail.com).

## 1. Ce qui est simulé dans la maquette

Tout ce qui suit est **faux dans le prototype** et doit être fait par le serveur. Rien de cela ne doit partir en production tel quel.

| Dans la maquette | Dans le produit | Service (cahier B.4) |
|---|---|---|
| `store.ts` (`useProto`, `localStorage`) | API REST + TanStack Query côté React | tous |
| Fenêtre « Continuer avec Google » encadrée « Prototype » | OAuth 2.0 / OpenID Connect Google, vrai écran de Google | Identité |
| Code SMS : tout code à 6 chiffres passe, `000000` échoue | OTP envoyé par SMS ou WhatsApp, durée de vie 5 min, 5 essais, stocké haché dans Valkey | Identité, Notifications |
| Validation en deux étapes (TOTP) | Secret TOTP chiffré, 10 codes de secours hachés | Identité |
| Numéro finissant par `0000` « déjà pris », adresses jetables refusées | Contrainte d'unicité + liste de domaines jetables tenue à jour | Identité |
| Vérification d'identité (KYC) sans fichier réel | Téléversement signé vers le stockage objet, chiffrement, file d'examen dans l'administration | Médias, Identité |
| Paiement Wave ou carte « confirmé » par un bouton | Session de paiement chez Wave, confirmation **uniquement** par webhook signé | Paiements |
| Clés API Wave : 12 caractères suffisent | Appel de vérification à Wave, clé chiffrée (jamais réaffichée) | Paiements |
| Analyse du risque (`orderRisk` dans `data.ts`) | Règles calculées côté serveur, partagées entre boutiques (refus de livraison, numéros bloqués) | Commandes |
| Statistiques d'exemple | Agrégats réels, sans outil publicitaire tiers | Statistiques |
| Traduction anglaise par dictionnaire (`storefront/i18n.ts`, `pages/i18n-merchant.ts`) | Clés de traduction dans le code (voir § 4) | front-end |

## 2. Principes à ne jamais casser

1. **Butiki ne garde jamais l'argent.** Chaque commerçant connecte son propre compte Wave Business ou son compte marchand carte. Le serveur crée des sessions de paiement avec la clé du commerçant ; il ne fait transiter aucun fonds.
2. **Une commande n'est « payée » que sur confirmation du prestataire.** Le retour du client sur la page de succès ne prouve rien ; seul le webhook signé fait foi.
3. **Idempotence partout où il y a de l'argent** : en-tête `Idempotency-Key` sur la création de paiement, et table des événements webhook déjà traités (clé unique sur l'identifiant de l'événement Wave).
4. **Isolation des boutiques** : filtre Hibernate + Row-Level Security PostgreSQL sur `shop_id` (cahier B.4).
5. **Conformité (loi ivoirienne n° 2013-546)** : informations légales obligatoires avant publication (art. 5), accusé de réception de commande (art. 22), consentement explicite aux offres par SMS et « STOP » (art. 14 et 15), archivage non modifiable des contrats et factures pendant 10 ans (art. 40).
6. **Pas de fausses données en production** : les données d'exemple de la maquette ne sont jamais chargées dans une vraie boutique.

## 3. Back-end Spring Boot : ce que chaque écran appelle

Java 21, Spring Boot 3, Spring Security (serveur de ressources JWT), Spring Data JPA, Flyway pour les migrations, Spring AMQP (RabbitMQ), Resilience4j pour Wave et l'opérateur SMS.

### Identité

| Écran | Méthode et route | Remarque |
|---|---|---|
| Création de compte, Google | `GET /oauth2/authorization/google` puis rappel | `spring-boot-starter-oauth2-client` ; on crée le compte au premier retour |
| Création de compte, téléphone | `POST /auth/otp` puis `POST /auth/otp/verify` | limitation de débit par numéro et par IP (Valkey) |
| Connexion, deux étapes | `POST /auth/2fa/verify` | TOTP (RFC 6238), fenêtre de ±1 période |
| Paramètres, appareils connectés | `GET /me/sessions`, `DELETE /me/sessions/{id}` | jetons de rafraîchissement révocables |
| Paramètres, identité | `POST /me/kyc` (URL signées), `GET /me/kyc` | statuts : `non_verifiee`, `en_cours`, `verifiee`, `refusee` |
| Paramètres, langue | `PATCH /me` `{ "locale": "fr" \| "en" }` | défaut : langue du pays de la boutique |

### Boutique et catalogue

| Écran | Méthode et route |
|---|---|
| Création de boutique (8 étapes) | `POST /shops` ; `GET /shops/slug-available?slug=` |
| Apparence, publicités | `PUT /shops/{id}/theme`, `CRUD /shops/{id}/ads` |
| Produits | `CRUD /shops/{id}/products`, `POST /shops/{id}/products/import` (CSV) |
| Informations légales | `PUT /shops/{id}/legal` — bloque `POST /shops/{id}/publish` tant qu'elles sont incomplètes |
| Livraison | `CRUD /shops/{id}/zones` |

### Commandes et paiements

| Écran | Méthode et route |
|---|---|
| Panier, paiement | `POST /orders` → `POST /payments/{orderId}/wave` (renvoie l'URL Wave) |
| Webhook Wave | `POST /webhooks/wave` — vérification de la signature HMAC, rejet hors fenêtre de temps, traitement idempotent |
| Liste et détail des commandes | `GET /shops/{id}/orders?status=&q=`, `PATCH /orders/{id}/status` |
| Bloquer un numéro | `POST /shops/{id}/blocked-phones` |
| Paiements, connexion Wave | `PUT /shops/{id}/providers/wave` (clé API et secret de signature, chiffrés au repos) |

Esquisse du webhook Wave :

```java
@PostMapping("/webhooks/wave")
ResponseEntity<Void> wave(@RequestHeader("Wave-Signature") String sig, @RequestBody byte[] body) {
    var shop = shops.byWebhookPath(...);
    if (!WaveSignature.valid(sig, body, shop.waveSecret(), clock)) return ResponseEntity.status(401).build();
    var event = json.readValue(body, WaveEvent.class);
    if (!processed.insertIfAbsent(event.id())) return ResponseEntity.ok().build(); // déjà traité
    payments.confirm(event); // publie PaiementConfirmé sur RabbitMQ → SMS au client, stock, statistiques
    return ResponseEntity.ok().build();
}
```

### Notifications

Les textes de l'écran **Messages** sont les modèles à reprendre côté serveur, par langue. Contraintes : alphabet GSM 7 bits (la maquette le vérifie avec `toGsm`), 160 caractères par SMS, nom d'expéditeur de 11 caractères au plus, lien court de suivi.

## 4. Front-end React

- Les composants de `packages/ui/src` sont réutilisés tels quels par `apps/backoffice`, `apps/vitrine` et `apps/admin` (voir `apps/README.md`).
- **Langues** : remplacer le traducteur de la maquette par des clés (par exemple `react-i18next` ou `next-intl` pour la vitrine). Les dictionnaires `storefront/i18n.ts` et `pages/i18n-merchant.ts` fournissent déjà les textes anglais validés : ils servent de point de départ aux fichiers `fr.json` et `en.json`.
- Respecter `docs/TON-ET-LEXIQUE.md` (typographie française, espaces insécables), `docs/MOUVEMENT.md` et `docs/ETATS-DES-ECRANS.md` (chargement, vide, erreur, hors connexion pour chaque écran).
- Tests de bout en bout : reprendre `docs/PLAN-DE-TEST.md` (Playwright et axe, 5 largeurs, clair et sombre).

## 5. Et Liferay ?

Avis franc, pour un projet qui connaît déjà Liferay : **ne pas l'utiliser pour le cœur de Butiki.**

- La vitrine doit s'afficher en moins de 3 s en 3G avec moins de 150 Ko de JavaScript (cahier B.3) ; un portail Liferay en est très loin.
- Le cahier impose la frugalité (serveurs virtuels à bas coût) : Liferay demande plusieurs Go de mémoire par instance, là où un service Spring Boot tient dans quelques centaines de Mo.
- Le découpage par services Spring Boot, la passerelle et les JWT sont déjà fixés ; Liferay ferait double emploi avec le service Identité et le rendu Next.js.

Là où l'expérience Liferay reste utile : la modélisation des rôles et permissions (proche de ce que demande l'administration Butiki), et éventuellement plus tard un **portail interne** (documentation de l'équipe support, procédures). Le Centre d'aide public, lui, reste en pages statiques Next.js pour le référencement et la 3G.

## 6. Ordre de développement conseillé

1. Identité (Google, OTP, JWT, deux étapes) et création de boutique.
2. Catalogue et vitrine en lecture, avec un vrai modèle de boutique.
3. Commandes avec paiement à la livraison (pas d'argent en ligne : risque le plus faible).
4. Paiements Wave (sessions, webhook, idempotence), puis carte.
5. Notifications (SMS d'accusé de réception obligatoire), abonnements et factures archivées.
6. Administration, vérification d'identité, signaux de fraude.
