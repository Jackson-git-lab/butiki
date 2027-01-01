# Développement en local

Le démarrage rapide est dans le [README](../README.md#démarrer-en-local). Voici comment lancer chaque partie à part.

```bash
# Dépendances : PostgreSQL, Valkey, RabbitMQ, Garage, Mailpit
cd infra/dev
make up          # crée .env depuis .env.example au premier lancement
make ps

# Back-end
cd ../../services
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

## Services et ports

La passerelle est le point d’entrée unique des applications. Elle valide les jetons et route vers les services :

- **identité** : comptes, connexion par code (SMS ou e-mail), Google, double validation TOTP, émission des JWT ;
- **commerce** : boutiques, catalogue, stock, commandes, abonnements, médias ;
- **paiements** : sessions de paiement, webhooks Jèko, journal des opérations ;
- **notifications** : envoi des SMS, e-mails et messages, en file d’attente.

| Service          | Port  |
| ---------------- | ----- |
| gateway          | 8080  |
| identity         | 8081  |
| commerce         | 8082  |
| payments         | 8083  |
| notifications    | 8084  |
| Console RabbitMQ | 15672 |
| Mailpit          | 8025  |
