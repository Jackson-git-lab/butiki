# ADR 0016 : Paystack pour le paiement par carte

- **Statut :** acceptée, portée précisée par l'[ADR 0018](0018-butiki-couvre-les-pays-ou-wave-fonctionne.md) (choix valable pour la Côte d'Ivoire)
- **Date :** 2026-12-06

## Contexte

Le paiement par carte Visa doit passer par un prestataire disponible en Côte d'Ivoire et certifié PCI DSS, avec une page de paiement hébergée pour que les données de carte ne passent jamais par nos serveurs (SAQ A). Comme pour Wave (ADR 0013), chaque commerçant ouvre son propre compte chez le prestataire et nous confie ses clés : il faut donc une inscription en ligne simple, un vrai mode test et une API documentée publiquement.

Candidats comparés (tarifs publics de décembre 2026, hors taxes) :

|                                  | Paystack                                             | CinetPay                                                 | PayDunya                             |
| -------------------------------- | ---------------------------------------------------- | -------------------------------------------------------- | ------------------------------------ |
| Carte locale / internationale    | 3,2 % / 3,8 %, grille publiée                        | environ 3,5 à 4 %, selon les sources                     | environ 2 à 3 %, grille non vérifiée |
| Page hébergée                    | oui (Checkout)                                       | oui (guichet)                                            | oui                                  |
| Mode test                        | clés de test dès l'inscription, cartes de test       | compte de test séparé                                    | oui                                  |
| Webhook                          | HMAC-SHA512 du corps brut, puis vérification par API | jeton HMAC-SHA256 (`x-token`), puis vérification par API | IPN avec hachage de la clé maître    |
| Mobile money (Wave, Orange, MTN) | 1,95 %                                               | oui                                                      | oui                                  |

## Décision

Le paiement par carte utilise **Paystack** (Checkout hébergé, API `transaction/initialize` puis `transaction/verify`). Le service Paiements accède au prestataire par une interface `FournisseurCarte` : Paystack en est la première implémentation, CinetPay la solution de repli si Paystack devient indisponible ou plus cher pour nos commerçants. Wave reste intégré en direct (ADR 0013), sans passer par Paystack.

## Compromis accepté

Paystack prend un peu plus que certains acteurs locaux sur la carte locale et demande au commerçant une entreprise enregistrée pour passer en production. L'attestation PCI DSS est à demander à l'ouverture du compte et à conserver. Le webhook historique est signé avec la clé secrète elle-même, sans horodatage : on vérifie toujours le statut par l'API avant d'enregistrer un paiement.

## Alternative écartée

CinetPay en premier choix : très répandu en Côte d'Ivoire, mais tarifs carte moins lisibles et documentation moins complète ; il reste le repli prévu par l'interface.
