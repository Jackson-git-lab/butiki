# ADR 0023 : Abonnement des commerçants

- **Statut :** acceptée. Les points marqués « provisoire » peuvent changer sans nouvel ADR ; les points « à confirmer » bloquent la mise en production, pas le développement. Précise le point 8 de l'[ADR 0021](0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md).
- **Date :** 2026-12-17

## Contexte

Une boutique se prépare gratuitement, puis le commerçant paie une offre mensuelle (Essentiel : 5 000 FCFA, 200 produits) pour la publier. Wave n'a pas de prélèvement automatique : chaque mois se paie par un lien. Déjà décidé : 7 jours de grâce après l'échéance, renouvellement par lien, argent des abonnements sur un compte Jèko de Butiki (ADR 0021). Paiements sait déjà créer une demande Jèko, la confirmer par relecture (webhook et tâche planifiée), garder un journal immuable et reverser ; mais tout y est lié à une commande et à la clé du commerçant. Contraintes : 10 pays Wave sans règle propre à un pays (ADR 0018), un seul serveur et 20 000 FCFA par mois (ADR 0022), factures conservées 10 ans sans modification.

## Décision

1. **Le domaine reste dans Commerce, module `subscriptions`** (ADR 0003) : offres, prix, essais, périodes, échéances, factures et quotas. Paiements ne fait que déplacer l'argent, comme pour une commande : Commerce calcule les montants et publie `commerce.subscription.awaiting-payment`, Paiements crée la demande et publie `payments.payment.confirmed` (`purpose = SUBSCRIPTION`). Le quota de produits est lu en mémoire par le catalogue (même déployable).
2. **`payments.payments` sert aussi aux abonnements** (`purpose = SUBSCRIPTION`) : `order_id` porte l'identifiant de l'échéance, `order_number` le libellé de la période, et une nouvelle colonne `platform_country` le compte de Butiki qui encaisse. Poller, webhook, jeton public, essais successifs et journal sont repris tels quels. La clé Jèko est choisie d'après `purpose`, jamais d'après la boutique.
3. **Le compte Jèko de Butiki est en configuration** (`butiki.payments.platform.<pays>`), pas dans `merchant_accounts` : clé, magasin, secret de webhook, devise, numéro Wave de destination, en variables chiffrées. Il est ouvert à la main avec Jèko (vérification KYB). Webhook à part : `/webhooks/jeko/platform/{country}`. Aucune route ne change la destination de l'argent.
4. **L'échéance est créée au clic** sur « Payer » (ou à J-5 pour le renouvellement), de façon idempotente : une seule échéance ouverte par boutique, une période payée une seule fois. Aucune demande Jèko n'est créée à l'avance.
5. **Lien de renouvellement public et signé** : HMAC de la période due avec une clé dédiée (`RENEWAL_LINK_KEY`). La page ne permet que de payer cette période : ni changement d'offre, ni facture, ni donnée personnelle.
6. **Reversement quotidien groupé** vers le Wave de Butiki, calculé sur nos lignes (paiements d'abonnement réussis non reversés), pas sur le solde Jèko, découpé par montant maximal, avec les mêmes règles de non-doublon que les reversements aux commerçants.
7. **Factures PDF** générées dans Commerce (bibliothèque libre, en mémoire), numérotées sans trou par un compteur pris dans la transaction de l'émission, rangées dans un compartiment Garage **privé**, ligne en base en ajout seul avec l'empreinte SHA-256 du PDF. Téléchargement servi par Commerce, propriétaire seulement : le compartiment reste inaccessible depuis Internet.
8. **Tâches planifiées simples** (`FOR UPDATE SKIP LOCKED`, date de prochaine action), sans Spring Batch. Les transitions se calculent à partir des dates enregistrées : une tâche en retard donne le même résultat.
9. **Prix par devise, sans conversion** (`plan_prices`). Une boutique dont la devise n'a pas de prix, ou dont le pays n'a pas de compte Jèko de Butiki, ne peut pas payer en ligne. L'équipe ajoute un prix daté, annoncé 30 jours à l'avance sauf pour le premier prix d'une devise ; une échéance déjà ouverte garde le sien, seuls ses frais sont recalculés.
10. **Une panne de paiement ne met jamais une boutique en pause** : si le paiement d'abonnement a été indisponible plus d'une heure pendant la grâce, la grâce est prolongée d'autant. La pause ne supprime rien et n'arrête ni les commandes en cours ni les reversements.

### Décisions provisoires

| Sujet                           | Choix                                                                                                                                         |
| ------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| Essai                           | 14 jours (`trial-days`), sans publication pendant l'essai ; payer ouvre la boutique et met fin à l'essai                                      |
| Droit à l'essai                 | un essai par compte propriétaire : sa deuxième boutique commence sans essai                                                                   |
| Double paiement d'une échéance  | un mois offert (période en crédit, utilisée à l'échéance suivante), facture émise, alerte ; jamais de remboursement automatique               |
| Pays sans paiement d'abonnement | essai prolongé tant qu'aucun moyen n'existe ; l'équipe peut activer une période payée hors ligne (échéance de type `MANUAL`, avec facture)    |
| Frais de paiement               | facturés sur une ligne séparée « frais du prestataire de paiement » (5 000 F + 153 F pour Essentiel en XOF)                                   |
| Calendrier des messages         | lien à J-5 (SMS et e-mail), rappel par e-mail à J-1, grâce jusqu'à J+7, avertissement à J+6 (SMS), pause à J+7 ; deux SMS au plus par période |
| Quota d'employés                | reporté aux offres Pro et Business ; Essentiel n'applique que le quota de produits                                                            |

### À confirmer

- **Mentions légales et fiscales des factures** : société émettrice (RCCM, NCC), adresse, régime de TVA (prix TTC ou HT). À valider par un comptable ; en attendant, ces mentions sont en configuration et leur absence bloque le démarrage en production.
- **Compte Jèko de Butiki** : ouverture au nom de la société, compatibilité avec le programme Service Provider, encaissement de commerçants d'autres pays de la même devise.

## Compromis accepté

Le nom `order_id` devient trompeur pour un abonnement (un commentaire de colonne l'explique, pas de renommage). Le lien de renouvellement permet à n'importe qui de payer à la place du commerçant : sans danger, et plus simple qu'une connexion par code depuis un SMS. Garage n'offre pas de verrouillage d'objet : l'immuabilité des factures tient à la base en ajout seul, à une clé d'accès sans droit de suppression et à la sauvegarde hors serveur. Le commerçant paie les frais Jèko (environ 3 %) en plus du prix. Le reliquat dû aux arrondis reste dans le magasin de Butiki.

## Alternatives écartées

Un service d'abonnement séparé (un conteneur de plus, hors budget). Une table de paiements propre aux abonnements (toute la machine à états recopiée). Le compte de Butiki enregistré comme une fausse boutique (mélange des clés des commerçants et de celle de Butiki). Des demandes Jèko créées à l'avance (durée de validité non documentée). Un reversement à chaque paiement (frais et appels multipliés). Spring Batch (schéma et dépendances inutiles pour quelques centaines de lignes par jour).
