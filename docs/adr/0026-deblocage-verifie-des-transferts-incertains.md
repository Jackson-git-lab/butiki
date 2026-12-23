# ADR 0026 : Déblocage vérifié des transferts au sort incertain

- **Statut :** acceptée.
- **Date :** 2026-12-22

## Contexte

Un transfert (reversement, remboursement ou virement vers Butiki) resté sans réponse, introuvable chez Jèko puis refusé au renvoi, est bloqué en `REVIEW_REQUIRED` : il est peut-être parti, donc rien ne doit repartir. Jusqu'ici il ne se débloquait qu'en base, sans trace, et une erreur payait deux fois.

## Décision

1. **L'équipe constate un fait, vérifié auprès de Jèko pendant l'appel.** Pas de « marquer payé » : un administrateur ne peut rien affirmer que Jèko contredit.
2. **Deux décisions**, réservées à `ADMIN` avec une authentification récente ([ADR 0025](0025-socle-de-securite-de-l-administration.md)) :
   - `CHECK` relit Jèko, au besoin avec l'identifiant du transfert (référence, montant et devise doivent correspondre), et applique la réponse par le chemin habituel ;
   - `NOT_SENT` clôt l'essai si son dernier envoi, renvois compris, a plus de 24 h (`butiki.payments.review.not-sent-after`) et si la liste de Jèko, lue en entier, ne le contient pas. Une réponse illisible n'est jamais une absence.
3. **Aucune décision n'envoie d'argent.** Après `NOT_SENT`, c'est le propriétaire qui relance son reversement ou son remboursement. Seul un virement vers Butiki, qui n'a pas de commerçant, est relancé par l'équipe, vers le contact configuré.
4. **Journal `payments.transfer_reviews`**, en ajout seul, écrit dans la même transaction que l'effet : qui, quoi, pourquoi, et ce que Jèko a répondu.
5. **Avant tout nouvel envoi, les essais déclarés jamais partis sont relus chez Jèko.** S'il en trouve un réussi ou en cours, il redevient l'essai du transfert et rien d'autre ne part ; illisible, l'envoi attend. Cela vaut pour la relance comme pour les reprises automatiques qui la suivent, même si aucun webhook n'arrive.
6. **Un webhook tardif peut contredire `NOT_SENT`.** Si rien n'est peut-être parti depuis, l'ancien transfert est rattaché et aucun autre ne part. Sinon l'argent est sans doute parti deux fois : compteur `butiki.payments.reviews.contradicted` et alerte `TransfertDeclareAbsentReussi`. Même alerte si ce webhook finit abandonné parce que Jèko est resté illisible : aucune lecture planifiée ne suit plus ce transfert.

## Conséquences

- La liste de Jèko n'est lue que sur 1 000 mouvements depuis le début de l'essai. Au-delà, l'absence n'est pas prouvée : ni `NOT_SENT` ni la relance ne passent, et rien ne part.
- Si Jèko ne répond pas, le dossier reste bloqué. S'il ne confirme que par écrit, le cas reste une intervention exceptionnelle en base.
- Les 24 h sont une hypothèse prudente, à confirmer avec Jèko avant la production. Le risque restant (transfert apparu après la relance) est signalé par le point 6, seulement si Jèko envoie le webhook avec la référence.
