# Données personnelles : registre des traitements

Ce registre décrit ce que Butiki fait aujourd'hui. Les évolutions décidées sont dans l'[ADR 0028](adr/0028-donnees-personnelles-export-suppression-conservation.md). Il n'a pas été relu par un juriste : bases légales, durées et formalités restent à confirmer. La loi et l'autorité de chaque pays sont dans [`contracts/privacy-rules.json`](../contracts/privacy-rules.json).

Il se met à jour dans la même modification que le code qui ajoute une donnée, un destinataire ou une purge.

## Responsable

L'éditeur de Butiki est responsable des comptes et de la sécurité de la plateforme. Pour les clients d'une boutique, le commerçant est présenté comme responsable et Butiki comme sous-traitant (à formaliser par contrat).

## Traitements

| Finalité                    | Personnes                                | Données                                                                                 | Service          | Destinataires hors Butiki               |
| --------------------------- | ---------------------------------------- | --------------------------------------------------------------------------------------- | ---------------- | --------------------------------------- |
| Compte et connexion         | commerçants, employés, clients connectés | téléphone, e-mail, nom, langue, identifiant Google, secrets de connexion, consentements | Identité         | Google, fournisseurs de SMS et d'e-mail |
| Équipe d'une boutique       | employés, invités                        | nom, contact invité, profil                                                             | Identité         | fournisseurs de SMS et d'e-mail         |
| Sécurité des comptes        | titulaires de compte                     | type d'événement, session, navigateur, empreinte d'adresse IP                           | Identité         | aucun                                   |
| Commandes et fichier client | clients des boutiques                    | nom, téléphone, e-mail, adresse de livraison, commandes, consentements                  | Commerce         | le commerçant                           |
| Refus de commandes          | numéros bloqués par une boutique         | téléphone, date du blocage                                                              | Commerce         | le commerçant                           |
| Assistance par l'équipe     | clients des boutiques, équipe            | consultation des commandes (téléphone masqué), journal des accès avec empreinte         | Commerce         | aucun                                   |
| Gestion de l'équipe         | équipe                                   | recherches de comptes (empreinte de l'adresse), changements de rôle et motif            | Identité         | aucun                                   |
| Signalements                | visiteurs qui signalent, sans compte     | motif, commentaire libre, empreinte d'adresse IP                                        | Commerce         | aucun                                   |
| Boutique et vendeur         | commerçants                              | identité et contacts légaux, photos, domaine personnalisé                               | Commerce, médias | visiteurs de la boutique                |
| Vérification du vendeur     | commerçants                              | résultat de la vérification de Jèko, empreinte du nom, décisions de l'équipe            | Commerce         | visiteurs de la boutique (badge)        |
| Abonnement et factures      | commerçants                              | nom, téléphone, e-mail de l'acheteur                                                    | Commerce         | aucun                                   |
| Paiement et reversement     | clients payeurs, commerçants             | numéro du payeur et du commerçant (chiffrés), références, montants, clés                | Paiements        | Jèko, le commerçant                     |
| Lutte contre la fraude      | clients, commerçants                     | empreintes de numéros, de noms et d'adresses IP, compteurs                              | Paiements        | aucun                                   |
| Messages                    | clients, commerçants                     | numéro, e-mail, contenu des variables                                                   | Notifications    | fournisseurs de SMS et d'e-mail         |

Compte acheteur d'une boutique (`/compte`) : la personne connectée relit les commandes passées avec son compte et les adresses qu'elle y a saisies, jamais celles de la fiche client du commerçant. La connexion est gardée par des cookies propres à l'hôte de la boutique.

## Conservation

| Donnée                                               | Durée actuelle                                                                                                                                                                                                                        |
| ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Compte (`accounts`)                                  | tant qu'il existe ; suppression à la demande, désactivée tant que les durées ne sont pas validées                                                                                                                                     |
| Demandes de suppression (`privacy_requests`)         | sans purge : identifiants et états seulement, pour rejouer les effacements après une restauration                                                                                                                                     |
| Empreinte des contacts d'un commerçant banni         | 3 ans après la suppression de son compte                                                                                                                                                                                              |
| Sessions et jetons                                   | jusqu'à leur expiration, puis purge                                                                                                                                                                                                   |
| Cookies du compte acheteur                           | 30 jours après la dernière utilisation, ou jusqu'à la déconnexion                                                                                                                                                                     |
| Journal de sécurité (`security_events`)              | purge quotidienne des événements de plus d'un an                                                                                                                                                                                      |
| Invitations                                          | contact effacé quand l'invitation n'est plus en attente ; nom de l'invité effacé 30 jours après la fin de l'invitation                                                                                                                |
| Fiche client et commandes                            | jusqu'à l'effacement demandé au commerçant, ou 30 jours après la fermeture de la boutique : l'identité est alors retirée, les montants, produits et dates restent. Les commandes antérieures aux fiches suivent le numéro de la fiche |
| Numéro bloqué                                        | jusqu'au déblocage, à l'effacement du client ou du compte de la personne, ou 30 jours après la fermeture de la boutique                                                                                                               |
| Identité du vendeur et médias                        | effacés 30 jours après la fermeture de la boutique, après un avis au propriétaire                                                                                                                                                     |
| Domaines personnalisés                               | jusqu'à leur retrait, ou à l'effacement des données de la boutique fermée                                                                                                                                                             |
| Vérification du vendeur                              | effacée avec les données de la boutique fermée ; le journal, sans nom, n'est pas purgé                                                                                                                                                |
| Signalements : commentaire et empreinte d'adresse IP | 1 an après la décision, ou 1 an après l'envoi d'un signalement jamais traité ; plus tôt à l'effacement des données de la boutique fermée                                                                                              |
| Points de retrait (adresse, téléphone)               | supprimés, avec leur copie sur les commandes, 30 jours après la fermeture de la boutique                                                                                                                                              |
| Numéro et clés de paiement du commerçant             | effacés à la fermeture de la boutique, une fois l'argent soldé                                                                                                                                                                        |
| Empreinte et numéro masqué d'un compte fermé         | 3 ans                                                                                                                                                                                                                                 |
| Factures d'abonnement                                | sans suppression ; durée légale à confirmer                                                                                                                                                                                           |
| Panier                                               | 1 jour après le dernier usage                                                                                                                                                                                                         |
| Événements publiés (outbox)                          | 7 jours                                                                                                                                                                                                                               |
| Numéro du payeur                                     | 90 jours                                                                                                                                                                                                                              |
| Empreinte et numéro masqué d'un paiement             | anonymisés après 3 ans, chaque jour                                                                                                                                                                                                   |
| Journal des webhooks                                 | 30 jours                                                                                                                                                                                                                              |
| Signaux de risque                                    | observations 90 jours, signaux 1 an, dossiers 3 ans                                                                                                                                                                                   |
| Décisions de l'équipe et journaux d'audit            | sans purge ; le journal des accès du support compris                                                                                                                                                                                  |
| Contacts et traces de messages (Notifications)       | 90 jours ; contenu vidé dès l'envoi terminé                                                                                                                                                                                           |
| Journaux des conteneurs                              | limités par la taille ; journaux d'accès Caddy 72 h quand ils sont activés                                                                                                                                                            |
| Sauvegardes PostgreSQL                               | environ 5 semaines, chiffrées                                                                                                                                                                                                         |
| Listes des identifiants effacés                      | 90 jours, sans donnée personnelle, copiées chiffrées hors du serveur pour [rejouer les effacements](exploitation/effacements.md) après une restauration                                                                               |
| Photos d'origine (métadonnées, position GPS)         | effacées après traitement, à défaut par la purge quotidienne (48 heures au plus) ; 30 jours dans la sauvegarde                                                                                                                        |
| Médias supprimés                                     | 30 jours dans la sauvegarde                                                                                                                                                                                                           |

Les files mortes RabbitMQ peuvent garder un message contenant un nom et un numéro : à traiter ou vider sous 30 jours.

## Droits des personnes

| Demande                 | Aujourd'hui                                                                                                                                                                                                                                                                    |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Client d'une boutique   | le propriétaire de la boutique exporte ou efface la fiche depuis le back-office ; l'export dit si le numéro est bloqué et l'effacement lève le blocage                                                                                                                         |
| Titulaire d'un compte   | télécharge ses données et, quand la suppression est activée, la demande ou l'annule depuis le back-office (« Compte et données ») ou la page `/mes-donnees` d'une boutique ; les autres demandes par e-mail à l'adresse de la politique de confidentialité, traitées à la main |
| Auteur d'un signalement | aucun compte ni contact n'est demandé : un signalement ne se retrouve ni par un export ni par la suppression d'un compte. Sur demande par e-mail désignant la boutique, le produit et la date, un administrateur efface le commentaire et l'empreinte                          |

## Suppression d'un compte

Désactivée par défaut (`ACCOUNT_DELETION_ENABLED=false`) : elle est irréversible. La personne la demande (authentification récente, second facteur s'il est activé), tous ses contacts sont prévenus avec un lien d'annulation, et elle a 7 jours pour changer d'avis. Elle est refusée pour un compte de l'équipe, et tant qu'une boutique possédée n'est pas fermée puis effacée.

Effacé : le compte, ses sessions, connexions externes, consentements, appartenances, blocages de son numéro vérifié, et l'identité portée par ses commandes et ses fiches clients (mêmes règles de rapprochement que l'export : contact vérifié seulement). Conservé : montants et dates des commandes, factures, journal de sécurité (1 an), journaux d'audit, dossiers de fraude.

Une demande non aboutie au bout de 20 jours déclenche une alerte. Les demandes reçues par e-mail suivent [leur procédure](exploitation/demandes-personnes.md).

Avant de l'activer en production : validation par un juriste, ancienne version arrêtée (elle ne connaît pas le statut `ERASING`), files RabbitMQ créées, liste des effacements copiée chaque jour. Le remboursement en cours n'est pas visible de Commerce et ne retient pas la suppression : Paiements garde de son côté le numéro du payeur, chiffré, 90 jours.

## À confirmer par un juriste ou par l'autorité

- journal des accès du support : durée de conservation ;
- signalements : base légale de l'empreinte d'adresse, durée de conservation, et liste des produits interdits par pays ;
- refus de commandes par numéro : base légale, information de l'acheteur, et maintien ou non du blocage après une demande d'effacement ;
- droit à l'effacement : conditions, exceptions et délai de réponse ;
- formalité préalable auprès de l'autorité (déclaration ou autorisation) ;
- conservation comptable et archivage électronique : durée, et possibilité d'anonymiser les commandes ;
- rôles respectifs de Butiki et du commerçant ;
- pays d'hébergement, sous-traitants et transferts hors du pays ;
- durée et base légale des empreintes contre la fraude ;
- loi, autorité et durées de chaque pays avant son ouverture ;
- violation de données, mineurs, décès.
