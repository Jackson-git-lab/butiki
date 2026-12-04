# Environnement de développement

Les dépendances des services tournent dans Docker ; les services Spring Boot et les applications front tournent sur le poste.

| Service | Image | Adresse | Usage |
| --- | --- | --- | --- |
| PostgreSQL 16 | `postgres:16-alpine` | `localhost:5432` | Une base et un utilisateur par service : `identity`, `commerce`, `payments`, `notifications` |
| Valkey | `valkey/valkey:9-alpine` | `localhost:6379` | Cache, OTP, limitation de débit (persistance AOF) |
| RabbitMQ | `rabbitmq:4.2-management-alpine` | `localhost:5672`, console http://localhost:15672 | Événements entre services |
| Garage | `dxflrs/garage:v2.6.0` | S3 sur http://localhost:3900 | Images et fichiers (bucket `butiki-media`) |
| Mailpit | `axllent/mailpit:v1.34` | SMTP `localhost:1025`, boîte http://localhost:8025 | Capture les e-mails envoyés en développement |

## Démarrer

Prérequis : Docker avec Docker Compose v2, `make`.

```bash
cd infra/dev
make up      # crée .env depuis .env.example, démarre, attend les healthchecks, prépare Garage
make ps      # état et santé des conteneurs
```

| Commande | Effet |
| --- | --- |
| `make up` | Démarre les conteneurs et attend qu'ils soient sains |
| `make down` | Arrête les conteneurs ; les données restent dans les volumes |
| `make reset` | Arrête tout et **supprime les données** (bases, files, fichiers) |
| `make logs s=postgres` | Suit les journaux d'un service |
| `make psql db=identity` | Ouvre `psql` sur une base |
| `make garage-init` | Recrée la clé S3 et le bucket des médias (idempotent) |

## Configuration

Toutes les valeurs sont dans `.env`, créé à partir de [`.env.example`](.env.example) et ignoré par Git. Elles ne servent qu'en local ; les secrets de production ne passent jamais par ce fichier (ADR 0010, B.10 du cahier des charges).

Chaque service n'a accès qu'à sa propre base : l'utilisateur `identity` ne peut pas se connecter à la base `payments` (« shared nothing », ADR 0003). Les bases sont créées au premier démarrage par [`postgres/init-databases.sh`](postgres/init-databases.sh) ; après une modification de ce script, `make reset` puis `make up`.
