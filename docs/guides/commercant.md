# Guide du commerçant

Ce guide couvre l'espace de gestion de votre boutique (le back-office). Votre boutique a une adresse publique `https://<votre-boutique>` ; vos clients y commandent et paient sans compte.

## Créer votre boutique

1. Ouvrez **Bienvenue** et inscrivez-vous. Vous pouvez utiliser un code reçu par SMS ou par e-mail, ou votre compte Google.
2. L'assistant vous demande le nom de la boutique, son adresse et son **pays**. Le pays fixe la devise, le format des numéros de téléphone et la langue de la vitrine. Il ne se change plus après l'inscription.
3. Ajoutez vos premiers produits, puis publiez la boutique depuis **Paramètres**.

Pour vous reconnecter, ouvrez **Connexion**.

## Menu

| Écran             | À quoi il sert                                                                                     |
| ----------------- | -------------------------------------------------------------------------------------------------- |
| Tableau de bord   | Vue d'ensemble de l'activité                                                                       |
| Commandes         | Liste des commandes, détail, changement de statut, bon de commande imprimable, remboursement       |
| Clients           | Fiches clients, consentements, export et effacement des données d'un client                        |
| Produits          | Catalogue, photos, catégories ; import d'un fichier CSV (le modèle est téléchargeable sur la page) |
| Apparence         | Couleurs, logo et présentation de la vitrine                                                       |
| Partager          | Lien, QR code et affiche imprimable pour faire connaître la boutique                               |
| Livraison         | Options de livraison et zones de livraison                                                         |
| Codes promo       | Création, activation, désactivation et suppression de codes                                        |
| Statistiques      | Ventes dans le temps                                                                               |
| Paiements         | Moyens de paiement et numéro Wave qui reçoit les versements                                        |
| Offres            | Abonnement de votre boutique à Butiki                                                              |
| Paramètres        | Mentions légales, publication ou mise hors ligne de la boutique, export comptable                  |
| Compte et données | Télécharger vos données personnelles (ouvert aussi aux employés)                                   |

## Votre domaine

Avec les offres Pro et Business, la boutique peut être servie à votre propre adresse, par exemple `www.maboutique.com`. Achetez le domaine chez le bureau d'enregistrement de votre choix (Butiki n'en vend pas), puis, dans **Apparence**, ajoutez-le. Chez ce bureau, créez les deux enregistrements affichés : le **TXT**, qui prouve que le domaine est à vous, et le **CNAME** (ou A/AAAA pour un domaine sans www). Cliquez sur **Contrôler** ; la propagation peut prendre quelques heures, et le contrôle a aussi lieu chaque jour.

- Deux domaines au plus ; choisissez le principal, l'autre renvoie vers lui.
- Votre adresse Butiki reste ouverte : les liens déjà envoyés fonctionnent toujours.
- Le panier des clients et l'application installée sont propres à chaque adresse.
- Ne supprimez pas les enregistrements : sans eux, vous êtes prévenu et le domaine est désactivé après 7 jours.
- Si votre offre ne comprend plus de domaine, vos visiteurs sont renvoyés vers votre adresse Butiki.

## Produits interdits

Certains produits ne peuvent pas être vendus : armes, drogues, médicaments sur ordonnance, espèces protégées, contrefaçons, faux documents, et tout ce qu'interdit la loi de votre pays. Les clients peuvent signaler un produit ou une boutique ; l'équipe Butiki vérifie avant d'agir.

Un produit retiré par Butiki disparaît de la boutique et ne peut pas être remis en vente. Sa fiche affiche le motif. Les commandes déjà passées restent à honorer. Écrivez-nous si vous pensez qu'il s'agit d'une erreur.

## Vos données personnelles

L'écran **Compte et données** télécharge un fichier JSON : votre compte et vos connexions, vos commandes, et pour vos boutiques leurs informations, factures et compte de paiement (numéro masqué). Il demande de confirmer votre identité, est limité à 5 fois par jour, et vous êtes prévenu à chaque fois. Gardez ce fichier en lieu sûr.

## Commandes

Une commande passe par les statuts suivants : **en attente de paiement**, **payée**, **en préparation**, **expédiée**, **livrée**, puis éventuellement **annulée** ou **remboursée**. Les statuts possibles dépendent du moyen de paiement choisi par le client.

Les moyens de paiement proposés aux clients sont :

- **Wave**, payé via l'agrégateur Jèko ;
- **paiement à la livraison**, encaissé par votre livreur.

Le paiement par carte n'est pas encore disponible.

Le remboursement d'une commande payée en ligne est réservé au propriétaire de la boutique.

### Refuser les commandes d'un numéro

Depuis le détail d'une commande (**Bloquer ce numéro**) ou la page **Numéros bloqués** des clients. Les commandes suivantes de ce numéro sont refusées ; l'acheteur voit un simple échec, sans savoir pourquoi. Les commandes déjà passées ne changent pas, et le déblocage est immédiat. Réservé au propriétaire et aux employés au profil Gérant.

## Export comptable

Avec l'offre Business, le propriétaire télécharge depuis **Paramètres** un fichier CSV des ventes et des remboursements, ou des factures d'abonnement, sur 366 jours au plus, après avoir confirmé son identité. Une vente est datée de son paiement ou, à la livraison, de la remise au client. Les frais indiqués sont ceux que le client a payés. Le montant d'un remboursement que vous avez déclaré vous-même n'y figure pas.

## Paiements et versements

- Le prix des commandes payées par Wave est reversé sur votre compte Wave, par l'intermédiaire de Jèko. Butiki ne garde pas l'argent de vos ventes.
- Le numéro Wave de versement se confirme avec un code reçu sur ce numéro, depuis **Paiements**.

## Abonnement

La boutique se prépare gratuitement. Pour la publier, choisissez une offre mensuelle dans **Offres** et réglez-la par lien de paiement. Les factures sont listées dans la même page.

À l'échéance, la boutique reste active pendant 7 jours de grâce. Chaque renouvellement se paie par un nouveau lien : il n'y a pas de prélèvement automatique.

Les abonnements sont encaissés sur le compte de Butiki. Un paiement en panne ne met jamais la boutique en pause.

## Équipe

Les offres Pro et Business, qui ne sont pas encore en vente, permettront d'ajouter des employés. Dans Paramètres, la carte « Équipe » sert à inviter une personne par e-mail ou par téléphone, avec un profil : Vendeur (commandes et catalogue), Préparateur (commandes) ou Gérant (commandes, catalogue, clients, livraison, codes promo, statistiques). L'argent, l'apparence et la publication restent à vous.

Le lien d'invitation est affiché une seule fois et vaut 7 jours. La personne doit se connecter avec l'adresse ou le numéro que vous avez indiqué. Un numéro de téléphone ne reçoit pas de SMS : partagez le lien vous-même. Retirer une personne coupe son accès aussitôt, sans toucher à son compte.
