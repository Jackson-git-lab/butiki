# ADR 0003 : Services Spring Boot par domaine, trois déployables au lancement

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, B.4

## Contexte

Le domaine se découpe naturellement en neuf services (identité, catalogue, commandes, paiements, abonnements, médias, notifications, recherche, statistiques). Neuf microservices dès le premier jour coûteraient trop cher à exploiter pour une petite équipe et un budget de 20 000 FCFA par mois.

## Décision

Des services Spring Boot 3 (Java 21) découpés par domaine, chacun avec sa base (« shared nothing »). Au lot 1, trois déployables : **Identité**, **Commerce** (boutique, catalogue, commandes, abonnements en modules Maven séparés avec des schémas distincts) et **Paiements**, plus le worker **Notifications** et la **passerelle**. Aucune bibliothèque métier partagée : seuls les contrats (OpenAPI, schémas d'événements) le sont. REST/JSON à l'extérieur, événements RabbitMQ entre services.

## Compromis accepté

Le découpage reste à piloter : un module de Commerce ne doit jamais lire les tables d'un autre, pour pouvoir être extrait sans réécriture.

## Alternative écartée

Un monolithe sans frontières (plus simple au début, coûteux à découper) ou neuf microservices dès le départ (exploitation trop lourde).
