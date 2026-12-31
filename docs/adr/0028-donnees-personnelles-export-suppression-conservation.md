# ADR 0028 : Données personnelles : export, suppression et conservation

- **Statut :** acceptée. Les points juridiques restent à valider par un juriste.
- **Date :** 2026-12-27

## Contexte

Une personne doit pouvoir obtenir ses données et supprimer son compte, alors que les données sont réparties entre quatre services et que des pièces comptables, des journaux d'audit et des dossiers de fraude doivent rester. Butiki couvre plusieurs pays ([ADR 0018](0018-butiki-couvre-les-pays-ou-wave-fonctionne.md)), chacun avec sa loi. Aujourd'hui, seuls l'export et l'effacement d'un client par son commerçant existent. Le [registre des traitements](../donnees-personnelles.md) décrit chaque donnée et son sort.

## Décision

Le point 1 est réalisé. La suppression (points 2 à 6) est implémentée, mais désactivée par défaut en production tant que les durées ne sont pas validées par un juriste.

1. **Export immédiat**, à la demande de la personne connectée et authentifiée depuis moins de 10 minutes. Chaque service renvoie sa part par HTTP, le navigateur assemble un fichier JSON. Aucune archive n'est gardée sur nos serveurs.
2. **Suppression différée** : annulable pendant 7 jours, puis exécutée. Identité pilote par l'outbox et RabbitMQ ([ADR 0007](0007-rabbitmq-pour-les-evenements-entre-services.md), [ADR 0008](0008-saga-outbox-et-idempotence-pour-le-paiement.md)), Commerce efface d'abord, le compte est supprimé en dernier. Les événements ne portent que des identifiants.
3. **Commerçant** : il ferme d'abord sa boutique, l'argent en cours est soldé, puis il peut supprimer son compte. L'identité des clients et du vendeur est effacée 30 jours après la fermeture, après un avis.
4. **Conservé** : factures, montants des commandes et des paiements (identité effacée quand c'est possible), journaux d'audit, dossiers de fraude. Empreintes contre la fraude gardées 3 ans, y compris celles des contacts d'un commerçant banni qui supprime son compte.
5. **Nouveau compte après suppression** : un nouvel essai gratuit est possible, plutôt que de garder une trace de tout le monde.
6. **Verrou** : la suppression est irréversible ; elle reste désactivée en production tant qu'un juriste n'a pas validé les durées. L'autorité de protection est à consulter avant le lancement.
7. **Règles par pays dans `contracts/privacy-rules.json`**, jamais dans le code : loi, autorité, délai de réponse, durée comptable, date de validation. Une valeur inconnue vaut `null`. Le pays de la boutique décide des durées comptables ; pour un compte sans boutique, le délai de réponse le plus court s'applique. Tant qu'aucun délai légal n'est connu, l'objectif interne est de 30 jours au plus.
8. **Pas d'ouverture sans validation** : un test refuse un pays `open` dans `countries.json` dont `reviewedOn` est vide, avec une exception temporaire pour le pays déjà ouvert, à retirer avant le lancement.

Les durées techniques (purges) sont des réglages `butiki.*`, modifiables sans migration.

## Options écartées

- **Appels HTTP depuis Identité pour supprimer** : reprises et délais à réécrire, couplage à chaque service.
- **Procédure manuelle** : sujette aux erreurs ; gardée en secours pour une personne qui ne peut plus se connecter.
- **Règles écrites dans le code** : chaque nouveau pays ou avis juridique demanderait une modification du code.

## Conséquences

- Identité aura besoin d'une outbox et d'une liaison à RabbitMQ ; une panne de RabbitMQ ne devra pas bloquer la connexion.
- Les effacements devront être rejoués après la restauration d'une sauvegarde, avant de rouvrir le trafic.
- Ouvrir un pays demande d'abord de remplir et de faire valider son entrée.
- Aucun service payant ni conteneur n'est ajouté.
