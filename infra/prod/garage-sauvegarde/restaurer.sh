#!/usr/bin/env bash
# Restaure un jeu depuis le dépôt distant vers un compartiment Garage VIDE (refuse sinon).
# Usage : restaurer.sh factures|medias|effacements
# effacements : récupère les listes d'identifiants effacés dans SAUVEGARDE_EFFACEMENTS_DIR (ajoutées aux locales).
# Le compartiment cible est celui de GARAGE_FACTURES_BUCKET / GARAGE_MEDIAS_BUCKET, sur GARAGE_S3_ENDPOINT.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=commun.sh
. ./commun.sh

if [ "${1:-}" = effacements ]; then
  destination="${SAUVEGARDE_EFFACEMENTS_DIR:-/effacements}"
  rclone copy --immutable --stats-one-line -v "chiffre:effacements" "$destination"
  log "listes récupérées dans $destination"
  exit 0
fi

case "${1:-}" in
  factures) cible="garagefactures:${GARAGE_FACTURES_BUCKET}"; source="chiffre:factures" ;;
  medias)   cible="garagemedias:${GARAGE_MEDIAS_BUCKET}";     source="chiffre:medias" ;;
  *) echo "Usage : $0 factures|medias|effacements" >&2; exit 2 ;;
esac

if [ -n "$(rclone lsf --max-depth 1 "$cible" | head -n 1)" ]; then
  echo "Le compartiment cible n'est pas vide : restauration refusée" >&2
  exit 1
fi
rclone copy --immutable --stats-one-line -v "$source" "$cible"
# Contrôle : mêmes noms, mêmes tailles des deux côtés (les objets chiffrés sont comparés après déchiffrement).
rclone check --size-only --one-way "$source" "$cible"
log "restauration terminée : $source -> $cible"
