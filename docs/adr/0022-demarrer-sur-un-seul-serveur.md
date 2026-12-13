# ADR 0022 : Démarrer sur un seul serveur

- **Statut :** acceptée. Précise l'[ADR 0010](0010-demarrer-sur-deux-vps-avec-docker-compose.md) pour le démarrage ; les deux serveurs restent la cible.
- **Date :** 2026-12-13

## Contexte

Butiki n'a pas encore de clients. Le budget est de 20 000 FCFA par mois **tout compris**, SMS inclus : deux serveurs ne laissent pas assez pour le reste.

## Décision

1. **Un seul VPS de 8 Go**, avec les mêmes fichiers Docker Compose et Caddy. Ni second serveur, ni réplica PostgreSQL, ni WireGuard entre serveurs.
2. **Sauvegardes chiffrées hors du serveur, obligatoires avant la mise en production** : PostgreSQL (copie complète chaque jour, journaux WAL archivés au plus toutes les 5 min) et images (copie quotidienne), chez un autre hébergeur. Les clés de chiffrement et les secrets sont gardés ailleurs que sur le serveur. Restauration testée chaque trimestre.
3. **Supervision légère** : sonde externe de disponibilité, alertes sur le disque, la mémoire, l'échec d'une sauvegarde et les files mortes, journaux Docker avec rotation. Grafana, Loki et Tempo ne tournent pas en production.
4. **Moins de SMS** : au plus deux par commande pour le client (accusé de réception, puis expédition ou annulation) ; le commerçant est prévenu par e-mail quand son adresse est connue. `NOTIFICATIONS_REDUCED_SMS=false` rétablit un SMS à chaque étape.

## Compromis accepté

Une panne du serveur arrête les commandes et les paiements jusqu'à la remise en route, faite à la main. Le cache CDN peut encore montrer des vitrines. Objectifs : disponibilité de 99 %, **RPO ≤ 15 min** pour la base (24 h pour les images), **RTO ≤ 8 h**. Après une restauration, les paiements et reversements sont rapprochés avec Jèko avant de reprendre les reversements.

Le client n'est pas averti par SMS du paiement, de la préparation, de la remise, ni d'une annulation après l'expédition : le lien de suivi le montre.

## Passage à deux serveurs

Revenir à l'ADR 0010 dès que l'un de ces cas se présente :

- les abonnements couvrent le coût du second serveur trois mois de suite ;
- une panne a dépassé le RTO, ou les arrêts dépassent l'objectif sur un mois ;
- la mémoire ou le processeur restent au-dessus de 80 % aux heures de pointe.

## Alternative écartée

Deux petits serveurs au même prix : trop peu de mémoire sur chacun pour les services Java et les données.
