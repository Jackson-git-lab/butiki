# ADR 0027 : Droits des employés et révocation immédiate

- **Statut :** acceptée.
- **Date :** 2026-12-24

## Contexte

Un propriétaire doit pouvoir confier une partie de sa boutique à des employés (offres Pro et Business). L'argent (paiements, compte de reversement, remboursements, abonnement, factures) lui reste réservé. Un employé retiré ne doit plus rien voir, sans attendre les 15 minutes d'un jeton d'accès, et sans être déconnecté de sa propre boutique s'il en a une.

## Décision

1. **Trois profils fixes**, traduits en permissions dans le jeton (claim `shop_permissions`) : Vendeur (`ORDERS`, `CATALOG`), Préparateur (`ORDERS`), Gérant (`ORDERS`, `CATALOG`, `CUSTOMERS`, `DELIVERY`, `PROMOTIONS`, `STATS`). Les services ne connaissent que les permissions. Des cases à cocher resteraient possibles sans les changer.
2. **Refus par défaut.** Un employé ne passe que sur une route marquée `@StaffAccess`, avec la permission voulue, et tant que l'offre comprend la fonction `TEAM` (403 `team.not-in-plan` sinon). Aucune permission ne porte sur l'argent, l'équipe, l'apparence ou la publication. Dans Paiements, toutes les routes de boutique sont au propriétaire.
3. **Révocation par date de péremption du compte** : `auth:tokens-stale:{accountId}` dans Valkey, écrite après le commit du retrait, lue par la passerelle avec la liste des sessions fermées. Un jeton émis jusque-là est refusé (401 `auth.stale-token`), le front le renouvelle et reçoit ses droits à jour. Fermer les sessions aurait déconnecté l'employé partout.
4. **Pas de jeton aux anciens droits** : l'émission lit les appartenances avec `FOR SHARE`, le retrait prend `FOR UPDATE`.
5. **Jeton d'employé de 5 minutes.** Si Valkey est en panne, la passerelle laisse passer et l'accès s'arrête à l'expiration.
6. **Changement de boutique** par `POST /auth/shop`, sous `/auth` car le cookie de rafraîchissement n'est envoyé que là.
7. **Invitation** : jeton de 256 bits gardé en empreinte SHA-256, valable 7 jours, à usage unique, dans le fragment du lien. Le lien ne suffit pas : le compte doit avoir vérifié le contact invité. L'envoi ne passe pas par Notifications (il faudrait une outbox dans Identité et le jeton en clair dans un événement) ; un e-mail perdu se renvoie.
8. **Offre et plafond** : l'invitation entre par Commerce, qui connaît l'offre ; Identité compte les employés et les invitations en attente sous verrou de la ligne du propriétaire.

## Conséquences

- Une nouvelle route de boutique est fermée aux employés tant qu'on ne l'ouvre pas ; un test de Commerce les énumère toutes.
- Une requête d'employé lit l'offre de la boutique (quelques lectures SQL) ; à mettre en cache si cela se mesure.
- `security` se déploie en même temps qu'Identité et Commerce : un ancien jeton d'employé sans `shop_permissions` n'a aucun droit.
- Revenir à l'ancienne version après la première invitation rouvrirait aux employés les routes qui ne vérifient pas `owns` : mettre d'abord leurs appartenances de côté.
