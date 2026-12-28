# Butiki

[![CI back-end](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-backend.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-backend.yml)
[![CI front-end](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-frontend.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-frontend.yml)

Butiki permet à un commerçant d'ouvrir sa boutique en ligne depuis son téléphone et d'encaisser ses clients par Wave ou à la livraison. Les paiements Wave passent par l'agrégateur Jèko ; le paiement par carte est prévu mais pas encore disponible.

Butiki s'adresse aux commerçants des pays où Wave fonctionne (Côte d'Ivoire, Sénégal, Mali, Burkina Faso, Niger, Cameroun, Guinée, Gambie, Sierra Leone, Ouganda) : le pays de la boutique fixe la devise, le format des numéros et la langue de la vitrine. Interface en français et en anglais.

## Fonctionnalités

- **Commerçant** : boutique publiée avec sa vitrine, catalogue (produits, catégories, photos, import CSV), commandes et statuts, clients, livraison, codes promo, statistiques, affiche et QR code de partage, abonnement.
- **Acheteur** : vitrine par boutique, panier, commande, paiement et suivi par lien, sans compte.
- **Équipe Butiki** : administration des boutiques (modération), signaux de risque, suivi des paiements.

Le guide du commerçant est dans [docs/guides/commercant.md](docs/guides/commercant.md), celui de l'équipe dans [docs/guides/administration.md](docs/guides/administration.md).

## Structure

```
apps/
  vitrine/     boutiques publiques (Next.js, rendu serveur, PWA)
  landing/     site public de Butiki (Next.js)
  backoffice/  espace commerçant (React, Vite)
  admin/       administration de la plateforme (React, Vite, accès restreint)
packages/
  ui           design system partagé (React, Tailwind CSS, shadcn/ui) et prototype
  i18n         textes de l'interface en français et en anglais
  api-client   client de l'API, généré depuis la spécification OpenAPI
contracts/     schémas des événements et référentiel des pays
services/      back-end Java 21 / Spring Boot 4 : passerelle, identité, commerce, paiements, notifications
infra/         environnement de développement (dev) et production (prod)
tools/         faux Jèko (jeko-sim), export OpenAPI, audit qualité
tests/         tests de bout en bout (e2e) et de charge
docs/          architecture, décisions techniques, guides et exploitation
```

## Stack

|               |                                                                                  |
| ------------- | -------------------------------------------------------------------------------- |
| Front         | React 19, Vite, TypeScript, Tailwind CSS v4, shadcn/ui ; Next.js pour la vitrine et le site public |
| Back          | Java 21, Spring Boot 4, Spring Cloud Gateway, Maven multi-modules, Flyway        |
| Données       | PostgreSQL 16, Valkey, RabbitMQ, stockage S3 (Garage)                            |
| Outils        | pnpm, Docker Compose, Testcontainers, GitHub Actions                             |
| Observabilité | Micrometer, OpenTelemetry, Prometheus, Loki, Tempo, Grafana                      |

## Architecture en bref

La passerelle (Spring Cloud Gateway) est le point d'entrée unique des applications. Elle valide les jetons et route vers les services :

- **identité** : comptes, connexion par code (SMS ou e-mail), Google, double validation TOTP, émission des JWT ;
- **commerce** : boutiques, catalogue, stock, commandes, abonnements, médias ;
- **paiements** : sessions de paiement, webhooks Jèko, journal des opérations ;
- **notifications** : envoi des SMS, e-mails et messages, en file d'attente.

Chaque service a sa base PostgreSQL. Les services échangent des événements par RabbitMQ. Valkey sert au cache, aux codes de connexion et aux compteurs de débit. Les fichiers (images, factures) sont stockés sur Garage (S3).

Les décisions sont dans [docs/adr](docs/adr). Le détail est dans [docs/architecture.md](docs/architecture.md), les événements dans [docs/evenements.md](docs/evenements.md) et les prestataires externes dans [docs/prestataires.md](docs/prestataires.md).

## Lancer le projet en local

Prérequis : Java 21, Node.js 20+, pnpm 9, Docker.

```bash
# Dépendances : PostgreSQL, Valkey, RabbitMQ, Garage, Mailpit
cd infra/dev
make up          # crée .env depuis .env.example au premier lancement
make ps

# Back-end
cd services
./mvnw verify                        # build + tests (Testcontainers)
./mvnw install -DskipTests           # une fois : installe les modules partagés (observability, security, messaging)
./mvnw -pl identity spring-boot:run  # http://localhost:8081/actuator/health
# Paiements exige une clé maître (openssl rand -base64 32, à générer une fois et garder) et une clé d'empreinte
PAYMENTS_SECRETS_KEY=<clé> PAYMENTS_HASH_KEY=<autre clé> ./mvnw -pl payments spring-boot:run

# Faux Jèko (paiements sans compte réel) : http://localhost:8090, voir tools/jeko-sim
make -C ../infra/dev jeko

# Observabilité : Grafana sur http://localhost:3001 (tableau de bord « Butiki : services »)
make -C ../infra/dev observabilite
OTLP_EXPORT=true ./mvnw -pl identity spring-boot:run   # envoie aussi traces et journaux

# Front
pnpm install
pnpm dev                             # prototype, http://localhost:5173
pnpm dev:backoffice                  # espace commerçant, http://localhost:5174 (passerelle requise)
pnpm dev:admin                       # administration, http://localhost:5175 (passerelle requise)
pnpm dev:vitrine                     # boutiques, http://localhost:3000
pnpm dev:landing                     # site public, http://localhost:3002
```

| Service          | Port  |
| ---------------- | ----- |
| gateway          | 8080  |
| identity         | 8081  |
| commerce         | 8082  |
| payments         | 8083  |
| notifications    | 8084  |
| Console RabbitMQ | 15672 |
| Mailpit          | 8025  |

## Tests

```bash
# Back-end (Docker requis pour Testcontainers)
cd services && ./mvnw verify

# Faux Jèko
services/mvnw -f tools/jeko-sim/pom.xml verify

# Front : depuis la racine
pnpm test
pnpm typecheck
pnpm lint
pnpm format:check

# Bout en bout : démarrer la pile de test, puis lancer les scénarios
tests/e2e/scripts/stack.sh up
pnpm --filter @butiki/e2e e2e
```

Les tests de charge sont dans [tests/charge](tests/charge).

## Documentation

- [Guide du commerçant](docs/guides/commercant.md) et [guide d'administration](docs/guides/administration.md)
- [Architecture](docs/architecture.md), [décisions](docs/adr), [données](docs/donnees.md), [événements](docs/evenements.md), [données personnelles](docs/donnees-personnelles.md)
- [Prestataires externes](docs/prestataires.md) et [accessibilité](docs/accessibilite.md)
- [Exploitation](docs/exploitation) : [déploiement](docs/exploitation/deploiement.md), [sauvegardes](docs/exploitation/sauvegardes.md), [supervision](docs/exploitation/supervision.md)

## Auteur

Koffi Koffi Jacques-son, développeur web à Abidjan. [GitHub](https://github.com/Jackson-git-lab)

## Licence

[MIT](LICENSE)
