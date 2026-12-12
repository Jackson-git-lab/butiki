# ADR 0013 : Butiki n'encaisse jamais : chaque commerçant reçoit l'argent sur son propre compte

- **Statut :** acceptée, remplacée pour Wave par l'[ADR 0021](0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md). Le principe « Butiki n'encaisse jamais » est conservé ; Butiki se rémunère aussi par des frais sur les paiements Wave.
- **Date :** 2026-12-04

## Contexte

Le cahier laissait ouvert le modèle d'encaissement : agrégateur (la plateforme encaisse puis reverse) ou compte marchand du commerçant. Encaisser pour le compte de tiers demande un agrément auprès de la BCEAO, une lourde conformité et une trésorerie à gérer.

## Décision

Butiki ne détient jamais l'argent. Chaque commerçant connecte son propre compte Wave Business (clé API et secret de signature) et, s'il le souhaite, son compte marchand carte. Le service Paiements crée les sessions avec les identifiants du commerçant, chiffrés au repos, et vérifie les webhooks avec son secret. Le paiement à la livraison reste toujours disponible. Butiki se rémunère uniquement par les abonnements.

## Compromis accepté

Le commerçant doit ouvrir lui-même un compte Wave Business (pièce d'identité, registre du commerce), ce qui peut exclure les commerçants informels ; Butiki ne contrôle ni les remboursements ni les litiges ; il faut stocker des secrets par boutique. La saga de l'ADR 0008 reste valable, sans reversements.

## Alternative écartée

Le modèle d'agrégateur : parcours plus simple pour le commerçant, mais agrément et responsabilité financière hors de portée au lancement.
