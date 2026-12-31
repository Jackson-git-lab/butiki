# Vérifications de sécurité

Revue appuyée sur l'OWASP Top 10, avec des contrôles automatiques.

| Risque (OWASP Top 10)                        | Contrôle                                                                        |
| -------------------------------------------- | ------------------------------------------------------------------------------- |
| Contrôle d'accès                             | Tests d'isolation entre boutiques et des droits des employés (CI back-end)      |
| Composants vulnérables, chaîne logicielle    | Trivy sur les dépendances et les images (`securite.yml`, `images.yml`)          |
| Secrets exposés                              | gitleaks sur tout l'historique (`securite.yml`)                                 |
| Configuration, injection, en-têtes, erreurs  | Analyse OWASP ZAP de la pile locale (`zap.yml`)                                 |
| Authentification, journalisation, conception | Tests des services et revue manuelle : pas de contrôle automatique d'ensemble  |

## Isolation entre boutiques

Une boutique ne lit ni ne modifie jamais les données d'une autre. Les tests le vérifient à trois niveaux :

- **toutes les routes `/shops/{shopId}/…`** : le jeton d'une autre boutique reçoit 403. Les routes sont lues dans
  l'application (`StaffRoutesTest` de Commerce et de Paiements) : une nouvelle route est couverte sans rien ajouter ;
- **les identifiants d'une autre boutique sur sa propre route** (produit, commande, client…) : introuvables. À écrire
  pour chaque nouvelle route qui prend un identifiant ;
- **la base** : filtre Hibernate et Row-Level Security (`ShopIsolationTest`, `RowLevelSecurityTest`).

## Analyse ZAP

`zap.yml` tourne chaque lundi, à la demande, et sur les PR qui le modifient. Il démarre la pile de bout en bout avec une
boutique de démonstration, puis :

1. analyse passive (baseline) de la vitrine de cette boutique ;
2. analyse active de l'API publique, à partir des contrats de `contracts/openapi/`.

**Cibles : la pile du runner, rien d'autre.** Ne jamais lancer ces analyses contre la production ou un serveur tiers :
l'analyse active envoie des requêtes d'attaque.

Il échoue sur toute alerte de risque élevé, ou si un rapport manque. Les rapports HTML et JSON sont dans l'artefact
`zap`, le tableau des alertes dans le résumé du workflow. Les alertes moyennes et faibles sont à lire, sans bloquer.

Une règle ne s'ignore que dans `tests/securite/zap/regles.tsv`, avec sa raison sur la même ligne.

Limites :

- l'API est analysée sans session : les routes protégées ne sont vérifiées que sur leur refus ;
- le back-office, l'administration et le site public ne sont pas analysés ;
- la pile tourne sans Caddy : les en-têtes et le TLS de production ne sont pas vérifiés.
