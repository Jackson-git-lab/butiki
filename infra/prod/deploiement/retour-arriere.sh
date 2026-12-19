#!/usr/bin/env bash
# Revient à la version précédente : redémarre l'autre jeu avec la version qu'il portait,
# attend sa santé, bascule Caddy, puis arrête le jeu en cours.
# La base de données n'est pas restaurée : le schéma reste celui de la version la plus récente,
# que l'ancien code doit supporter (expand / contract).
set -euo pipefail

# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
preparer

actif=$(lire_etat couleur)
[[ -n $actif ]] || echec "aucun déploiement enregistré : rien à annuler"
cible=$(autre_couleur "$actif")
version=$(lire_etat version-"$cible")
[[ -n $version ]] || echec "pas de version précédente enregistrée pour le jeu $cible"
journal "Retour arrière : jeu $actif (version $(lire_etat version-"$actif")) vers jeu $cible (version $version)"

demarrer_donnees || echec "services de données indisponibles"
# Les images de l'ancienne version sont déjà sur le serveur ; sinon on les retélécharge.
demarrer_jeu "$cible" --pull || demarrer_jeu "$cible" || echec "démarrage du jeu $cible impossible"
attendre_jeu "$cible" || { journaux_jeu "$cible"; arreter_jeu "$cible"; echec "le jeu $cible n'est pas sain : le trafic reste sur $actif"; }
basculer "$cible" "$actif" || { arreter_jeu "$cible"; echec "bascule échouée : le trafic reste sur $actif"; }

ecrire_etat couleur "$cible"
ecrire_etat precedente "$actif"
arreter_jeu "$actif"
journal "Retour arrière terminé : trafic sur le jeu $cible (version $version)"
