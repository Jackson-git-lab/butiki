# Butiki

Butiki permet à un commerçant d'ouvrir sa boutique en ligne en quelques minutes, depuis son téléphone, et d'encaisser ses clients par Wave, par carte ou à la livraison. L'interface est en français et en anglais, les prix en FCFA. Lancement en Côte d'Ivoire.

## Organisation du monorepo

```
apps/        Applications front : back-office commerçant, vitrine, administration
packages/    Code front partagé (@butiki/ui : design system)
services/    Back-end Java 21 / Spring Boot 4 : passerelle, identité, commerce, paiements, notifications
infra/       Environnement de développement (Docker Compose) et déploiement
contracts/   Contrats d'API (OpenAPI) et schémas des événements
docs/        Architecture, décisions (ADR), design system, marque
```

Les dossiers se remplissent au fil des tickets du Lot 0.

## Pile technique

| Couche | Choix |
| --- | --- |
| Front | React, Vite, TypeScript, Tailwind CSS v4, shadcn/ui ; Next.js pour la vitrine |
| Back | Java 21, Spring Boot 4, Spring Cloud Gateway, Maven multi-modules |
| Données | PostgreSQL 16 (une base par service), Valkey, RabbitMQ, stockage S3 |
| Outillage | pnpm 9, Docker, GitHub Actions |

## Architecture

Vue d'ensemble et schémas : [docs/architecture.md](docs/architecture.md). Décisions et compromis : [docs/adr/](docs/adr/README.md).

## Démarrer

Prérequis : Node.js 20 ou plus, pnpm 9.

```bash
pnpm install
pnpm dev        # prototype validé (espace commerçant, vitrine, admin) sur http://localhost:5173
pnpm typecheck
```

Les dépendances des services (PostgreSQL, Valkey, RabbitMQ, Garage, Mailpit) démarrent avec `make up` depuis [`infra/dev`](infra/dev/README.md) ; les services avec `./mvnw` depuis [`services`](services/README.md).

La maquette et le design system sont décrits dans [docs/DESIGN-SYSTEM.md](docs/DESIGN-SYSTEM.md) et [docs/ARCHITECTURE-INTERFACES.md](docs/ARCHITECTURE-INTERFACES.md). L'audit qualité du prototype (accessibilité, débordements, typographie) se lance avec `tools/qa/audit.py`.

## Contribuer

Les conventions (branches, commits, pull requests) sont décrites dans [CONTRIBUTING.md](CONTRIBUTING.md).

## Auteur

Butiki est conçu et développé par **Koffi Koffi Jacques-son**, développeur web à Abidjan.

- GitHub : https://github.com/Jackson-git-lab

## Licence

[MIT](LICENSE)
