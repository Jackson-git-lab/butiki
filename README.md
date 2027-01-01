# Butiki

[![CI back-end](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-backend.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-backend.yml)
[![CI front-end](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-frontend.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-frontend.yml)
[![Bout en bout](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-e2e.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-e2e.yml)
[![Infrastructure](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-infra.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/ci-infra.yml)
[![Sécurité](https://github.com/Jackson-git-lab/butiki/actions/workflows/securite.yml/badge.svg)](https://github.com/Jackson-git-lab/butiki/actions/workflows/securite.yml)

Butiki permet à un commerçant d'ouvrir sa boutique en ligne depuis son téléphone et d'encaisser ses clients par Wave ou à la livraison. Les paiements Wave passent par l'agrégateur Jèko ; le paiement par carte est prévu mais pas encore disponible.

Butiki s'adresse aux commerçants des pays où Wave fonctionne (Côte d'Ivoire, Sénégal, Mali, Burkina Faso, Niger, Cameroun, Guinée, Gambie, Sierra Leone, Ouganda) : le pays de la boutique fixe la devise, le format des numéros et la langue de la vitrine. Interface en français et en anglais.

## Aperçu

Boutique de démonstration, avec des données fictives.

| Vitrine                                                                                  | Sur téléphone                                                                                      |
| ---------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------- |
| <img src="docs/images/vitrine.webp" alt="Liste des produits d’une boutique" width="560"> | <img src="docs/images/vitrine-mobile.webp" alt="Accueil d’une boutique sur téléphone" width="180"> |

| Espace commerçant                                                               | Administration                                                                            |
| ------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| <img src="docs/images/backoffice.webp" alt="Accueil du commerçant" width="400"> | <img src="docs/images/administration.webp" alt="Tableau de bord de l’équipe" width="400"> |

## Fonctionnalités

- **Commerçant** : boutique publiée avec sa vitrine, catalogue (variantes, photos, import CSV), commandes, clients, livraison, codes promo, statistiques, publicités, équipe, domaine personnalisé.
- **Acheteur** : panier, commande, paiement et suivi par lien, sans compte ; compte facultatif.
- **Équipe Butiki** : modération et signalements, vérification des vendeurs, signaux de risque, paiements, offres.

Certaines fonctions dépendent de l’offre du commerçant. Les guides : [commerçant](docs/guides/commercant.md) et [administration](docs/guides/administration.md).

## Architecture

```mermaid
flowchart TB
  navigateurs(["Acheteurs, commerçants, équipe"])

  subgraph front["Applications"]
    vitrine["Vitrine (Next.js)"]
    backoffice["Espace commerçant (React)"]
    admin["Administration (React)"]
  end

  passerelle["Passerelle (Spring Cloud Gateway)"]

  subgraph services["Services (Java 21, Spring Boot 4)"]
    identite["Identité"]
    commerce["Commerce"]
    paiements["Paiements"]
    notifications["Notifications"]
  end

  donnees[("PostgreSQL, une base par service")]
  files{{"RabbitMQ"}}
  cache[("Valkey")]
  stockage[("Garage (S3)")]
  jeko["Jèko (Wave)"]

  navigateurs --> front --> passerelle
  passerelle --> identite & commerce & paiements
  passerelle --> cache
  identite & commerce & paiements & notifications --> donnees
  identite & commerce & paiements <--> files
  files --> notifications
  identite --> cache
  commerce --> stockage
  paiements <--> jeko
```

Les décisions sont dans [docs/adr](docs/adr), le détail dans [docs/architecture.md](docs/architecture.md).

## Démarrer en local

Prérequis : Java 21, Node.js 20+, pnpm 9, Docker, make, curl, et environ 4 Go de mémoire libre. Aucun compte chez un prestataire n’est nécessaire : un faux Jèko tient lieu de Wave.

```bash
git clone https://github.com/Jackson-git-lab/butiki.git && cd butiki
pnpm install
tests/e2e/scripts/stack.sh up --dev   # dépendances, services et vitrine
pnpm dev:backoffice                   # http://localhost:5174, dans un autre terminal
pnpm dev:admin                        # http://localhost:5175, dans un autre terminal
```

- Les codes de connexion arrivent dans Mailpit : http://localhost:8025.
- Une boutique publiée est servie sur `http://<adresse>.localhost:3000`.
- Après un paiement sur le faux Jèko, revenez à la main : l’adresse de retour est celle de production.
- Pour ouvrir l’administration, connectez-vous une première fois, puis donnez le rôle au compte avec `make -C infra/dev psql db=identity` : `update identity.accounts set platform_role = 'ADMIN' where email = 'vous@example.org';`
- Arrêt : `tests/e2e/scripts/stack.sh down` (ajoutez `--volumes` pour effacer les données).

Lancer un service seul, l’observabilité et les ports : [docs/developpement.md](docs/developpement.md).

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

|               |                                                                                                    |
| ------------- | -------------------------------------------------------------------------------------------------- |
| Front         | React 19, Vite, TypeScript, Tailwind CSS v4, shadcn/ui ; Next.js pour la vitrine et le site public |
| Back          | Java 21, Spring Boot 4, Spring Cloud Gateway, Maven multi-modules, Flyway                          |
| Données       | PostgreSQL 16, Valkey, RabbitMQ, stockage S3 (Garage)                                              |
| Outils        | pnpm, Docker Compose, Testcontainers, GitHub Actions                                               |
| Observabilité | Micrometer, OpenTelemetry, Prometheus, Loki, Tempo, Grafana                                        |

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

- [Architecture](docs/architecture.md), [décisions](docs/adr), [données](docs/donnees.md), [événements](docs/evenements.md), [données personnelles](docs/donnees-personnelles.md)
- [Prestataires externes](docs/prestataires.md) et [accessibilité](docs/accessibilite.md)
- [Développement](docs/developpement.md) et [contribution](CONTRIBUTING.md)
- [Exploitation](docs/exploitation) : [déploiement](docs/exploitation/deploiement.md), [sauvegardes](docs/exploitation/sauvegardes.md), [supervision](docs/exploitation/supervision.md)

## Auteur

Koffi Koffi Jacques-son, développeur web à Abidjan. [GitHub](https://github.com/Jackson-git-lab)

## Licence

[MIT](LICENSE)
