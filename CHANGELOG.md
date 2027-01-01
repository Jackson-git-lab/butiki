# Journal des versions

Toutes les modifications notables de Butiki sont listées ici.

Le format suit [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/).

## Non publié

### Ajouté

- **Tableau de bord, journal et équipe** (administration) : l'accueil montre ce qui attend l'équipe, les boutiques par pays, les commandes et le volume des 30 derniers jours par devise et les abonnements ; un service en panne est signalé au lieu d'afficher zéro. Un administrateur relit le journal des actions de l'équipe, tous services réunis, retrouve un compte par son adresse e-mail exacte et lui donne ou retire un rôle. Cette recherche est journalisée et limitée à 20 par heure. Le changement de rôle exige désormais un motif, et un compte suspendu ou en cours de suppression n'en reçoit pas.
- **Compte acheteur** (facultatif) : page `/compte` d’une boutique avec les commandes passées connecté et leurs adresses, reprises à la livraison ; la session n’a aucun droit de boutique ni d’équipe. Déployer Identité avant la vitrine, et ne pas revenir à une version antérieure d’Identité tant que des sessions d’acheteur existent : elle les renouvellerait sans cette limite.
- **Identité du vendeur vérifiée** : quand Jèko a vérifié le vendeur et ouvert son compte de paiement, la boutique affiche un badge en pied de page et sur la page Contact. Butiki ne reçoit ni ne garde aucune pièce. Un nom du vendeur modifié, ou saisi seulement après la vérification, n'a pas de badge tant que l'équipe ne l'a pas confirmé ; elle dispose d'une page « Vérifications » ; le commerçant suit l'état dans les paramètres. Déployer Commerce avant qu'un compte de paiement devienne actif : la file `commerce.account-identity` doit exister, et un compte déjà actif n'obtient le badge qu'à son prochain changement de statut.
- **Offres et tarifs** (administration) : l'équipe voit les offres, leurs prix en vigueur et à venir et la durée de l'essai ; un administrateur annonce un prix au moins 30 jours à l'avance (sauf le premier prix d'une devise) et propose ou retire une offre, avec un motif journalisé. Le commerçant voit le prix à venir dans son abonnement, et une échéance déjà ouverte garde son prix.
- **Produits interdits et signalements** : lien « Signaler » sur la fiche produit et au pied de la vitrine, sans compte ni script ; écran Modération dans l'administration pour traiter les signalements, retirer un produit ou le rétablir ; bandeau et motif chez le commerçant, qui ne peut pas remettre en vente un produit retiré. Une liste courte de mots (`contracts/prohibited-products.json`, à valider par un juriste) ouvre un signalement à vérifier sans bloquer la vente. Le commentaire et l'empreinte d'adresse IP d'un signalement sont effacés un an après la décision, ou un an après l'envoi d'un signalement jamais traité ; la politique de confidentialité le mentionne.
- **Points de retrait** (offre Business, pas encore en vente) : jusqu'à dix points saisis dans l'écran Livraison, choisis à la commande, rappelés sur la confirmation, le suivi, le détail de commande, le bon et le SMS « prête au retrait ». Sans point actif ou sans l'offre, le retrait se fait à la boutique comme avant.
- **Publicités de la boutique** (toutes les offres) : onglet « Publicités » d'Apparence pour 5 bannières, 4 emplacements, un bandeau de messages et une vente flash datée. La vitrine les affiche sans script supplémentaire ni défilement automatique. Les images sont des médias de la boutique et les liens mènent toujours à une page de la boutique ; tout est effacé avec les photos à la fermeture.
- **Domaine personnalisé** (offres Pro et Business) : le commerçant sert sa boutique à l'adresse qu'il a achetée, après preuve de propriété et contrôle DNS repris chaque jour ; certificat à la demande, adresse canonique, avis en cas d'échec. La vitrine répond désormais 404 à un hôte inconnu. Installation existante : créer l'enregistrement `boutiques.<domaine>` et voir [le déploiement](docs/exploitation/deploiement.md#domaines-personnalisés) ; déployer Notifications avant Commerce.
- **Sécurité du compte** (back-office, propriétaire et employés) : liste des appareils connectés, déconnexion d'un appareil ou de tous les autres (l'accès est coupé en 15 minutes au plus), et activation de la validation en deux étapes avec QR code et codes de secours, renouvellement des codes et désactivation. Aucune ville ni adresse n'est affichée : elles ne sont pas conservées.
- **Équipe d'une boutique** (offres Pro et Business, pas encore en vente) : invitation d'un employé par e-mail ou téléphone avec un lien à usage unique valable 7 jours, profils Vendeur, Préparateur et Gérant, renvoi, annulation, changement de profil et retrait immédiat. Le back-office a une carte « Équipe » dans les paramètres, une page d'invitation, un menu qui suit le profil et un choix de boutique.
- **Vue support** : l'administration retrouve une commande par le téléphone complet du client ou par la boutique et le numéro, en lecture seule, avec le téléphone masqué (50 résultats sur 90 jours). La fiche d'une boutique montre ses contacts publiés et, à la demande, ses dernières commandes. Chaque recherche et chaque lecture est journalisée. Le rôle `SUPPORT` ne modifie plus rien : les notes des dossiers de risque sont réservées à `ADMIN`.
- **Numéros bloqués** : le commerçant, ou un employé qui gère les clients, bloque un numéro depuis le détail d'une commande ou la page « Numéros bloqués » des clients, et le débloque. Les nouvelles commandes de ce numéro sont refusées sans que l'acheteur sache pourquoi. Le blocage est effacé avec le client, avec le compte de la personne et à la fermeture de la boutique, et figure dans les exports.
- **Provisionnement des serveurs** (Ansible, `infra/ansible`) : comptes, SSH par clé, mises à jour de sécurité, pare-feu ouvert à Cloudflare seulement sur 80 et 443, WireGuard et Docker ([serveurs](docs/exploitation/serveurs.md)).
- **Vérifications de sécurité** : analyse OWASP ZAP hebdomadaire de la pile locale (vitrine et API publique), bloquante sur les alertes de risque élevé, et tests d'isolation entre boutiques étendus à toutes les routes commerçant ([sécurité](docs/securite.md)).
- **Export comptable** (offre Business) : le propriétaire télécharge depuis les paramètres un CSV des ventes et des remboursements, ou des factures d’abonnement, sur 366 jours au plus, après une authentification récente. Le montant d’un remboursement déclaré par le commerçant, qui n’est pas conservé sur la commande, reste vide.
- **Écrans des données personnelles** : page « Compte et données » du back-office, annulation d'une suppression par le lien reçu, page « Mes données » des boutiques pour les acheteurs, politique de confidentialité à jour.
- **Suppression d'un compte** (désactivée par défaut) : demande avec authentification récente, avis à tous les contacts, 7 jours pour annuler, effacement de l'identité dans les commandes et les fiches clients puis suppression du compte. Refusée tant qu'une boutique n'est pas fermée et effacée. Identité se connecte désormais à RabbitMQ, dont la panne ne bloque pas la connexion.
- **Exploitation des effacements** : alerte quand une demande de suppression a plus de 20 jours ; liste quotidienne des identifiants effacés, sans donnée personnelle, copiée chiffrée hors du serveur ; rejeu de cette liste après une restauration, avant de rouvrir le trafic ; procédure des demandes reçues par e-mail. Installation existante : reconstruire l'image de la copie de Garage et mettre à jour le cron ([effacements](docs/exploitation/effacements.md)).
- **Fermeture d'une boutique** : le propriétaire ferme sa boutique depuis les paramètres. La vitrine et l'abonnement s'arrêtent, l'argent en cours est soldé, puis l'identité du vendeur, les photos et l'identité des clients sont effacées 30 jours plus tard, après un avis. Montants des commandes et factures sont conservés. L'équipe peut rouvrir la boutique pendant ce délai.
- **Vitrine** : boutiques publiques rendues côté serveur, recherche plein texte et recherche avancée, panier avec code promo, commande en invité ou avec compte, suivi de commande par lien, application installable avec un mode hors-ligne partiel, référencement, partage et affiche QR code de la boutique. Interface en français et en anglais.
- **Back-office commerçant** : assistant de création de boutique, catalogue (produits, variantes, stock, catégories, photos, import CSV et import d'images depuis des URL publiques), commandes et statuts, zones et frais de livraison, clients, codes promo, statistiques, apparence de la boutique, informations légales, offres et factures d'abonnement.
- **Administration** : modération des boutiques, moteur de risque avec dossiers et page des signaux, consultation des paiements, fiche clients par boutique, catalogue des offres, accueil. L'accès est réservé à l'équipe et exige une double validation TOTP.
- **Paiements** : paiement des commandes par Wave via Jèko, webhook Jèko, paiement à la livraison, reversement quotidien au commerçant, rapprochement quotidien, remboursements avec messages au payeur et au commerçant, changement du numéro Wave de versement, paiement des abonnements sur le compte de Butiki. Le paiement par carte n'est pas encore disponible.
- **Comptes** : connexion par code reçu par SMS ou par e-mail, connexion avec Google, double validation TOTP pour l'équipe.
- **Notifications** : SMS, e-mails et messages au client et au commerçant, envoyés depuis une file d'attente.
- **Exploitation** : déploiement bleu-vert avec Docker Compose, sauvegardes de PostgreSQL et du stockage Garage, procédure de reprise après sinistre, supervision (Prometheus, Grafana, Loki, Tempo), protection du serveur par CrowdSec, analyse des secrets, des dépendances et des images dans l'intégration continue, tests de charge et de bout en bout.

### Corrigé

- Aucune photo n’était traitée et aucune facture en PDF n’était rangée : Garage refusait les envois du serveur (« Invalid payload signature »).
- Le tableau de bord de l’administration et d’autres textes affichaient `{{time}}` ou `{{id}}` à la place de la valeur.
- Une offre sans limite d’employés affichait « Employés : au plus ».
- L’espace commerçant proposait « Se connecter » à une personne connectée et n’avait pas de bouton pour se déconnecter.
- Les informations légales citaient une loi ivoirienne aux boutiques de tous les pays.
- Sur téléphone, le panier débordait de l’écran et le champ de recherche coupait son libellé.
- En développement, les photos ne s’affichaient pas et leur envoi depuis l’espace commerçant était bloqué.
- **Restauration de PostgreSQL** : la commande manuelle et l'exercice de reprise ne trouvaient pas le dépôt des sauvegardes. Les réglages sont désormais lus sans rien exporter, même sans conteneur. La procédure supprime le conteneur arrêté avant son volume, et celle de Garage demande des clés en écriture ([sauvegardes](docs/exploitation/sauvegardes.md)).
- L'administration n'obtenait pas de certificat derrière le pare-feu : Caddy le signe désormais avec sa propre autorité. Installer sa racine sur les postes d'administration ([serveurs](docs/exploitation/serveurs.md#certificat-de-ladministration)).
- Les tâches planifiées suivent le déploiement (compte `butiki`, `~/butiki`), copie de Garage comprise, et le contrôle hebdomadaire de restauration lit ses réglages seul. Réinstaller avec `crontab ~/butiki/infra/prod/postgres/crontab`.
- La page « Mes données » des boutiques s’affiche de nouveau : ses textes n’étaient pas transmis au navigateur.
- Une invitation d'employé envoyée avant la fermeture d'une boutique ne peut plus être acceptée, même après une réouverture. Déployer Identité avant la prochaine fermeture, pour que sa file existe.
- Le reversement d'une commande se rouvre quand le commerçant déclare avoir remboursé.
- Les routes manquantes de la passerelle sont ajoutées.
- Le contrat OpenAPI de Commerce se génère de façon reproductible à partir des annotations.
- En production, le téléchargement des factures fonctionne : Commerce renvoie lui-même le PDF, au lieu de rediriger vers une adresse interne du stockage.
- En production, l'envoi des photos depuis le back-office passe par `media.`, seul ouvert aux URL d'envoi signées.
- Le logo de la boutique apparaît sur l'icône de l'application installée, qui n'affichait que la couleur de fond avec les logos envoyés (WebP).
- La fermeture d'une boutique efface aussi les fichiers laissés par un traitement d'image interrompu.

### Sécurité

- En production, chaque service ne reçoit plus que les variables qu'il lit (aucune pour les sites statiques) et se connecte à sa base avec son propre compte et son propre mot de passe. Installation existante : ajouter les `DB_PASSWORD_*` au fichier de secrets avant de déployer ([procédure sans coupure](docs/exploitation/secrets.md#comptes-de-base-des-services)).
- Tomcat est monté à la version 11.0.29 pour corriger la vulnérabilité CVE-2026-118028.
- Protection CSRF par double envoi du jeton.
- Jetons d'accès JWT signés en RS256, jeton de rafraîchissement à rotation, révocation des sessions.
- Limitation du débit par adresse IP et par boutique.
- Les vitrines, le back-office et l'administration ne peuvent plus être affichés dans un cadre. Une politique de sécurité du contenu (CSP) y est posée en mode signalement, sans rien bloquer.
- Changer le numéro de connexion demande une authentification récente, ferme les autres sessions et prévient le titulaire.
- Remplacer le numéro Wave avant l'activation du paiement demande une authentification récente et un code envoyé à ce numéro.
- Cinq codes de connexion faux bloquent l'adresse IP qui les a saisis, vingt au total bloquent le numéro ou l'e-mail ; les essais sont comptés avant d'être comparés.
- L'enregistrement d'une période payée hors ligne demande la validation en deux étapes et une authentification récente.
- L'adresse de boutique `pro`, celle du back-office, est réservée.
- Isolation des données entre boutiques, vérifiée par des tests de sécurité au niveau des lignes.
- Les actions sensibles de l'administration exigent une authentification récente.
- Le retour de la connexion Google n'est accepté que dans le navigateur qui l'a commencée.
- Une session fermée est aussi refusée sur les réglages de la validation en deux étapes.
- Les photos d'origine, qui gardent leur position GPS, sont effacées après traitement ; celles déjà stockées sont purgées définitivement.
- Le logo, la bannière et les photos de produit doivent venir des médias de la boutique. La vitrine n'appelle plus d'autre adresse pour un logo, ne suit pas les redirections et borne la lecture.
- Sur téléphone, la vitrine affiche le nom de la boutique en entier, les liens « Produits » et « Contact » et un champ de recherche lisible.
- Sur téléphone, le menu du back-office et de l’administration tient derrière un bouton « Menu » ; sur grand écran, « Se déconnecter » reste sur la ligne du logo.
- Les offres sans limite de produits n’affichent plus « 1000000 ».
- Le récapitulatif de la commande indique « Retrait gratuit » dès que le retrait est choisi, au lieu de « Selon la commune ».
- Un employé sans accès aux statistiques n’envoie plus de demande refusée au tableau de bord avant d’être redirigé.
