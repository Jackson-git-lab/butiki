# Services

Back-end de Butiki : Java 21, Spring Boot 4, Maven multi-modules ([ADR 0003](../docs/adr/0003-services-spring-boot-par-domaine-trois-deployables.md), [ADR 0015](../docs/adr/0015-spring-boot-4-au-lieu-de-spring-boot-3.md)).

| Module | Port | Rôle |
| --- | --- | --- |
| `gateway` | 8080 | Passerelle API (Spring Cloud Gateway) : routage, JWT, limitation de débit |
| `identity` | 8081 | Comptes, rôles, OTP, Google, deux étapes, émission des JWT |
| `commerce` | 8082 | Boutique, catalogue, commandes, abonnements (un module Maven chacun, assemblés par `commerce/app`) |
| `payments` | 8083 | Sessions Wave et carte, webhooks, journal des paiements |
| `notifications` | 8084 | Worker : SMS, WhatsApp, e-mails à partir des événements |

Chaque module est organisé **par domaine** : aucune bibliothèque métier n'est partagée entre services, seuls les contrats (`contracts/`) le sont. Les modules de `commerce` ne lisent jamais les tables les uns des autres.

## Commandes

Maven n'a pas besoin d'être installé : le wrapper `./mvnw` télécharge la bonne version.

```bash
./mvnw verify                       # compile, teste, vérifie le formatage, rapport de couverture
./mvnw spotless:apply               # formate le code (palantir-java-format)
./mvnw -pl identity spring-boot:run # démarre un service
curl localhost:8081/actuator/health
```

Les threads virtuels de Java 21 sont activés dans chaque service (`spring.threads.virtual.enabled`). Le rapport de couverture JaCoCo de chaque module est dans `target/site/jacoco/index.html`.
