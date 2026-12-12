# Butiki

[![CI back-end](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-backend.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-backend.yml)
[![CI front-end](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-frontend.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-frontend.yml)

Butiki permet à un commerçant d'ouvrir sa boutique en ligne depuis son téléphone et d'encaisser ses clients par Wave, par carte ou à la livraison. Butiki s'adresse aux commerçants des pays où Wave fonctionne (Côte d'Ivoire, Sénégal, Mali, Burkina Faso, Niger, Cameroun, Guinée, Gambie, Sierra Leone, Ouganda) : le pays de la boutique fixe la devise, le format des numéros et la langue de la vitrine. Interface en français et en anglais.

## Structure

```
apps/        applications front (site public, back-office, vitrine, administration)
packages/ui  design system partagé (React, Tailwind CSS, shadcn/ui) et prototype
packages/i18n  textes de l'interface en français et en anglais
contracts/   schémas des événements échangés entre services
services/    back-end Java 21 / Spring Boot 4 : passerelle, identité, commerce, paiements, notifications
infra/dev    dépendances de développement (Docker Compose)
docs/        architecture et décisions techniques
```

## Stack

|               |                                                                                  |
| ------------- | -------------------------------------------------------------------------------- |
| Front         | React 19, Vite, TypeScript, Tailwind CSS v4, shadcn/ui ; Next.js pour la vitrine et le site public |
| Back          | Java 21, Spring Boot 4, Spring Cloud Gateway, Maven multi-modules, Flyway        |
| Données       | PostgreSQL 16, Valkey, RabbitMQ, stockage S3 (Garage)                            |
| Outils        | pnpm, Docker Compose, Testcontainers, GitHub Actions                             |
| Observabilité | Micrometer, OpenTelemetry, Prometheus, Loki, Tempo, Grafana                      |

L'architecture est décrite dans [docs/architecture.md](docs/architecture.md), les choix techniques dans [docs/adr](docs/adr), les événements entre services dans [docs/evenements.md](docs/evenements.md), les prestataires externes dans [docs/prestataires.md](docs/prestataires.md).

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

# Front (prototype)
pnpm install
pnpm dev                             # http://localhost:5173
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

## Auteur

Koffi Koffi Jacques-son, développeur web à Abidjan. [GitHub](https://github.com/Jackson-git-lab)

## Licence

[MIT](LICENSE)
