#!/usr/bin/env bash
# Déploie une version sans coupure : démarre le jeu inactif (bleu ou vert), attend sa santé,
# bascule Caddy, garde l'ancien jeu un moment puis l'arrête. Si la santé échoue, rien ne change
# pour les visiteurs, ou l'ancien jeu reprend le trafic.
#
#   deployer.sh <version> [--avec-coupure]
#
# <version> : tag d'image (v1.2.3, sha-abc1234 ou main). --avec-coupure arrête l'ancien jeu avant
# de démarrer le nouveau : à réserver aux migrations incompatibles avec l'ancien code.
set -euo pipefail

usage() { echo "usage : $0 <version> [--avec-coupure]" >&2; exit 2; }

version=${1:-}
[[ -n $version ]] || usage
coupure=false
if [[ ${2:-} == --avec-coupure ]]; then coupure=true; elif [[ -n ${2:-} ]]; then usage; fi
[[ $version =~ ^(v[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?|sha-[0-9a-f]{7,40}|main)$ ]] \
  || { echo "Version invalide : $version" >&2; exit 2; }

# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
preparer --dechiffrer

actif=$(lire_etat couleur)
if [[ -z $actif ]]; then cible=bleu; else cible=$(autre_couleur "$actif"); fi
ancienne_version=$(lire_etat version-"$cible")
journal "Déploiement de $version : jeu actif ${actif:-aucun}, jeu cible $cible"

# Retour à l'état d'avant si le déploiement échoue avant ou pendant la bascule.
annuler() {
  journal "Déploiement annulé"
  journaux_jeu "$cible"
  arreter_jeu "$cible"
  if [[ -n $ancienne_version ]]; then ecrire_etat version-"$cible" "$ancienne_version"; fi
  # Avant tout redémarrage : l'ancien jeu doit retrouver les secrets avec lesquels il tournait.
  restaurer_secrets
  if $coupure && [[ -n $actif ]]; then
    journal "Redémarrage de l'ancien jeu $actif"
    demarrer_jeu "$actif" || true
  fi
}

ecrire_etat version-"$cible" "$version"

demarrer_donnees || { restaurer_secrets; echec "services de données indisponibles"; }
creer_comptes_base || { restaurer_secrets; echec "comptes de base non créés"; }

if ! $coupure; then
  demarrer_jeu "$cible" --pull || { annuler; echec "images introuvables ou démarrage impossible pour $version"; }
else
  journal "Mode avec coupure : l'ancien jeu s'arrête avant le nouveau"
  mapfile -t noms < <(noms_couleur "$cible")
  compose --profile "$cible" pull --quiet "${noms[@]}" || { annuler; echec "images introuvables pour $version"; }
  [[ -n $actif ]] && arreter_jeu "$actif"
  demarrer_jeu "$cible" || { annuler; echec "démarrage impossible pour $version"; }
fi

# Les migrations Flyway s'exécutent au démarrage de chaque service, avant qu'il se déclare prêt :
# attendre la santé, c'est attendre la fin des migrations. L'ancien code, encore en service,
# doit rester compatible avec le nouveau schéma (expand / contract, docs/donnees.md).
attendre_jeu "$cible" || { annuler; echec "le jeu $cible n'est pas en bonne santé : bascule abandonnée"; }

if ! basculer "$cible" "$actif"; then
  annuler
  echec "bascule échouée : le trafic reste sur ${actif:-aucun jeu}"
fi

ecrire_etat couleur "$cible"
[[ -n $actif ]] && ecrire_etat precedente "$actif"
journal "Trafic sur le jeu $cible (version $version)"

if [[ -n $actif ]] && ! $coupure; then
  if ! surveiller "$cible"; then
    journal "Retour automatique vers le jeu $actif"
    restaurer_secrets
    if basculer "$actif" ""; then
      ecrire_etat couleur "$actif"
      ecrire_etat precedente "$cible"
      arreter_jeu "$cible"
      echec "version $version retirée : le jeu $actif a repris le trafic"
    fi
    echec "retour automatique impossible, intervention manuelle nécessaire (jeux $actif et $cible)"
  fi
fi
[[ -n $actif ]] && arreter_jeu "$actif"
rm -f "$ENV_FILE.precedent"
journal "Déploiement de $version terminé"
