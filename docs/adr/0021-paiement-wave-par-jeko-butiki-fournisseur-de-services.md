# ADR 0021 : Paiement Wave par Jèko, Butiki fournisseur de services

- **Statut :** acceptée, sous réserve de l'accord de Jèko pour le programme Service Provider. Remplace l'[ADR 0013](0013-butiki-n-encaisse-jamais-chaque-commercant-recoit.md) pour Wave, précise le point 5 de l'[ADR 0018](0018-butiki-couvre-les-pays-ou-wave-fonctionne.md) pour Wave et précise l'[ADR 0008](0008-saga-outbox-et-idempotence-pour-le-paiement.md). Point 8 précisé par l'[ADR 0023](0023-abonnement-des-commercants.md).
- **Date :** 2026-12-12

## Contexte

L'API Wave Business directe n'est pas accessible à Butiki. Demander à chaque commerçant d'ouvrir un compte marchand chez un prestataire exclurait la plupart d'entre eux. Jèko propose un programme « Service Provider » : la plateforme crée le compte marchand par API, le commerçant fournit ses informations et son numéro Wave et passe une vérification d'identité hébergée par Jèko. Chaque marchand a un magasin dédié, piloté par une clé plateforme limitée à ce magasin ; une clé société sert à l'inscription et ne déplace pas d'argent. Jèko n'a pas d'environnement de test, ne garantit ni l'ordre ni l'unicité des webhooks (3 essais), n'en envoie aucun quand un paiement échoue, et limite les appels à 500 par minute.

Tant que Jèko n'a pas accepté Butiki comme Service Provider, le paiement Wave n'est pas ouvert.

## Décision

1. **Jèko, en Service Provider, pour Wave.** Le service Paiements inscrit le commerçant, lance sa vérification d'identité, crée son contact Wave et garde sa clé plateforme chiffrée (AES-256-GCM, clé maître hors base). Le commerçant n'ouvre aucun compte Jèko lui-même. Un commerçant qui a déjà un compte Jèko (réponse 409) est refusé en v1.
2. **Butiki ne détient jamais l'argent.** Le client paie dans le magasin Jèko du commerçant ; dès que la commande est payée, Paiements transfère le prix exact vers le Wave du commerçant. Un reversement ne part que vers le contact enregistré de la boutique, un remboursement que vers le payeur. Un changement de numéro Wave suspend les reversements pendant 24 h, et ne peut avoir lieu qu'une fois par semaine.
3. **Le client paie les frais.** Encaissement (frais Jèko plus 1 % pour Butiki, par le catalogue de frais Jèko) et reversement sont ajoutés au prix, sur le sous-total comme sur la livraison, et arrondis pour que le commerçant reçoive toujours le prix. Les taux sont dans la configuration par pays et recopiés sur chaque commande. Ces frais ne sont pas remboursés au client en cas de remboursement. Paiement à la livraison sans frais.
4. **Capacité par pays en configuration.** Un pays absent de `butiki.payments.online` n'a que le paiement à la livraison. Au lancement : Côte d'Ivoire, XOF.
5. **La vérification active fait foi.** Un paiement est confirmé par la lecture de son statut chez Jèko. Chaque abonnement aux webhooks a son propre secret, créé à l'inscription du commerçant par l'API, renvoyé une seule fois et gardé chiffré avec son compte ; la signature (HMAC-SHA256 du corps brut) est vérifiée avec ce secret. Le webhook déclenche la lecture du statut, une tâche planifiée la fait sans lui. Chaque essai de paiement et de reversement a une référence unique ; le rapprochement parcourt les transactions et compare leur référence, Jèko n'offrant pas de filtre par référence. Après un délai dépassé, un reversement est renvoyé avec la même référence, jamais avec une nouvelle tant que le premier n'est pas connu comme échoué.
6. **Saga (ADR 0008, précisée).** Commerce calcule les frais, crée la commande et réserve le stock ; Paiements crée la demande ; Commerce passe la commande `PAID` puis Paiements reverse. Un échec de paiement n'annule pas la commande (le client peut réessayer) ; l'expiration de la réservation l'annule. Un paiement arrivé après l'expiration reprend la commande si le stock est encore là, sinon il est remboursé. Après reversement, le remboursement est fait par le commerçant lui-même, par Wave, et il le déclare à Butiki.
7. **Un port, un faux Jèko.** Paiements parle à Jèko par une seule implémentation HTTP ; un simulateur (`tools/jeko-sim`) qui reproduit le comportement documenté sert au développement et à la CI. En production, l'adresse de Jèko est vérifiée au démarrage.
8. **Abonnements par Jèko sur le compte de Butiki.** Butiki a son propre compte marchand Jèko (entreprise de Butiki, vérification KYB). Le renouvellement se fait par un lien envoyé avant l'échéance, avec 7 jours de grâce après l'échéance. Les frais sont ajoutés au prix et reversés au Wave de Butiki.

## Compromis accepté

Butiki dépend d'un seul agrégateur et détient des clés capables de déplacer l'argent des commerçants : la sécurité de Paiements devient critique. Un remboursement après reversement ne peut pas être automatique : le commerçant rembourse lui-même et le déclare. Les frais payés par le client ne lui sont pas rendus. La vérification active consomme une part de la limite d'appels. Le simulateur peut s'écarter du vrai Jèko : l'écart sera mesuré au branchement.

## Alternatives écartées

L'API Wave directe (inaccessible). Un compte marchand ouvert par chaque commerçant (ADR 0013 : trop de commerçants exclus). Un encaissement sur un compte de Butiki suivi de reversements (agrément d'établissement de paiement hors de portée). La confirmation par webhook seul (aucun webhook d'échec, trois essais seulement).
