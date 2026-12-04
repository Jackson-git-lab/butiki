# ADR 0015 : Spring Boot 4 au lieu de Spring Boot 3

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Source :** cahier des charges v1.3, A.8 et B.4 ; précise l'ADR 0003

## Contexte

Le cahier des charges impose Spring Boot et cite la version 3. Au démarrage du développement (décembre 2026), la branche 3.5, dernière de Spring Boot 3, ne reçoit plus de correctifs open source depuis juin 2026. Spring Boot 4.0 (novembre 2025) et Spring Cloud 2025.1 sont stables et maintenus.

## Décision

Les services utilisent **Spring Boot 4.0** (Spring Framework 7, Jakarta EE 11) avec **Spring Cloud 2025.1** pour la passerelle, toujours sur **Java 21**. Le reste de l'architecture (ADR 0003 à 0009) ne change pas.

## Compromis accepté

Certaines ressources et bibliothèques tierces visent encore Spring Boot 3 ; les noms de quelques starters changent (`spring-boot-starter-webmvc`, `spring-cloud-starter-gateway-server-webflux`) et Jackson passe en version 3. Les montées de version mineures (4.0 vers 4.1) seront faites au fil de l'eau.

## Alternative écartée

Spring Boot 3.5 : conforme à la lettre du cahier, mais sans correctifs de sécurité open source pour une plateforme qui manipule des paiements.
