# Décisions d'architecture (ADR)

Chaque décision importante est consignée dans un court document : le contexte, la décision, le compromis accepté et l'alternative écartée. Une décision n'est jamais modifiée après coup : si elle change, un nouvel ADR la remplace et l'ancien passe au statut « remplacée ».

Les ADR 0001 à 0012 reprennent la synthèse du cahier des charges (B.13). Les ADR 0013 et 0014 consignent les écarts décidés avec la maquette validée ; l'ADR 0015, un écart technique (version de Spring Boot).

| N° | Décision |
| --- | --- |
| [0001](0001-vitrine-rendue-cote-serveur-avec-next-js.md) | Vitrine rendue côté serveur avec Next.js, derrière un CDN |
| [0002](0002-back-office-et-administration-en-spa-react.md) | Back-office et administration en SPA React + Vite |
| [0003](0003-services-spring-boot-par-domaine-trois-deployables.md) | Services Spring Boot par domaine, trois déployables au lancement |
| [0004](0004-multi-locataire-par-shop-id-et-row.md) | Multi-locataire par shop_id et Row-Level Security |
| [0005](0005-postgresql-comme-base-principale.md) | PostgreSQL comme base principale |
| [0006](0006-valkey-comme-cache-et-magasin-ephemere.md) | Valkey comme cache et magasin éphémère |
| [0007](0007-rabbitmq-pour-les-evenements-entre-services.md) | RabbitMQ pour les événements entre services |
| [0008](0008-saga-outbox-et-idempotence-pour-le-paiement.md) | Saga, outbox et idempotence pour le paiement |
| [0009](0009-authentification-sans-etat-jwt-rs256-et-cookie.md) | Authentification sans état : JWT RS256 et cookie HttpOnly |
| [0010](0010-demarrer-sur-deux-vps-avec-docker-compose.md) | Démarrer sur deux VPS avec Docker Compose |
| [0011](0011-logiciels-open-source-et-offres-gratuites-remplacables.md) | Logiciels open source et offres gratuites remplaçables |
| [0012](0012-recherche-dans-postgresql-avant-opensearch.md) | Recherche dans PostgreSQL avant OpenSearch |
| [0013](0013-butiki-n-encaisse-jamais-chaque-commercant-recoit.md) | Butiki n'encaisse jamais : chaque commerçant reçoit l'argent sur son propre compte |
| [0014](0014-ecarts-de-la-maquette-validee-sur-l.md) | Écarts de la maquette validée sur l'identité et la langue |
| [0015](0015-spring-boot-4-au-lieu-de-spring-boot-3.md) | Spring Boot 4 au lieu de Spring Boot 3 |

## Ajouter un ADR

Copier le modèle d'un ADR existant, prendre le numéro suivant, l'ajouter à ce tableau et le soumettre dans la pull request qui met en œuvre la décision.
