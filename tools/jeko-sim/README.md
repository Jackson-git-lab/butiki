# Faux Jèko

Imite l'API [Jèko](https://developer.jeko.africa) telle qu'elle est documentée, pour le développement et les tests. Tout est en mémoire ; aucun argent réel. Une différence constatée avec le vrai Jèko se corrige d'abord ici.

```bash
make -C infra/dev jeko                                        # conteneur, http://localhost:8090
services/mvnw -f tools/jeko-sim/pom.xml spring-boot:run       # ou sans Docker
services/mvnw -f tools/jeko-sim/pom.xml verify                # tests et format
```

Clés et catalogue de frais factices : voir `src/main/resources/application.yaml` et `infra/dev/.env.example`.

## Repères

- Montants en centimes (1 XOF = 100) ; frais arrondis au franc supérieur.
- Magasin de Butiki (abonnements) : créé au démarrage et après `/sim/reset`, avec une clé et un secret de webhook fixes (`jeko-sim.platform`, `JEKO_SIM_PLATFORM=false` pour le couper).
- Pages du client : `/sim/pay/{id}` et `/sim/compliance/{id}`.
- Webhooks envoyés aux seuls marchands abonnés (`business_webhook_subscriptions`), signés avec leur propre secret. L'adresse abonnée doit être en HTTPS ; en local, `JEKO_SIM_WEBHOOK_URL` en remplace l'hôte.
- Les numéros qui finissent par `0409` ont déjà un compte (409).
- `successUrl`, `errorUrl` et `callbackUrl` doivent être en HTTPS.
- Non simulés : rattachement d'un compte existant, escrow, liens de paiement.

## Commandes du simulateur

`GET /sim/state` montre magasins, soldes, transactions et webhooks envoyés. `POST /sim/reset` efface tout.

`POST /sim/faults` provoque une panne, une fois ou `count` fois :

```bash
curl -X POST localhost:8090/sim/faults -H 'Content-Type: application/json' -d '{"type":"CUT","path":"/transfers"}'
```

| `type` | Effet | Options |
| --- | --- | --- |
| `LATENCY` | réponse retardée | `delayMs`, `path` |
| `SERVER_ERROR` | 500 | `path`, `processed` (traiter quand même, non par défaut) |
| `CUT` | connexion coupée | `path`, `processed` (oui par défaut : réponse perdue) |
| `RATE_LIMIT` | 429 sur toute l'API | `durationSeconds` (600) |
| `WEBHOOK_LOST`, `WEBHOOK_DUPLICATE`, `WEBHOOK_BAD_SIGNATURE` | webhook perdu, doublé, mal signé | |
| `WEBHOOK_OUT_OF_ORDER` | le webhook part après le suivant | |
| `TRANSFER_COMPLIANCE_REQUIRED`, `TRANSFER_INVALID_NUMBER` | transfert refusé (400) | |
| `TRANSFER_ERROR` | transfert accepté puis en échec | |
| `AMOUNT_MISMATCH` | montant payé différent | `amountCents` (demandé + 1 F) |
| `PAYMENT_DELAYED` | paiement pris en compte plus tard | `delaySeconds` |
