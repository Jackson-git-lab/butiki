#!/usr/bin/env bash
# Copie les compartiments Garage vers le dépôt distant chiffré.
# Usage : sauvegarder.sh factures | medias | effacements | tout
#  - factures : copie seule, jamais de suppression propagée ; un objet déjà présent n'est jamais réécrit.
#  - medias   : synchronisation ; ce qui est supprimé ou remplacé à la source est déplacé dans
#               archive-medias/<date> et purgé après SAUVEGARDE_RETENTION_MEDIAS_JOURS jours (30 par défaut).
#  - effacements : copie des listes d'identifiants effacés (effacements/exporter.sh), gardées
#               SAUVEGARDE_RETENTION_EFFACEMENTS_JOURS jours (90 par défaut), plus que les sauvegardes de la base.
#               Échoue si aucune liste n'a été écrite depuis 26 h.
# Verrou par jeu (pas de chevauchement), alerte SAUVEGARDE_ALERTE_URL (succès, ou /fail), métriques textfile.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=commun.sh
. ./commun.sh

jeu="${1:-}"
retention="${SAUVEGARDE_RETENTION_MEDIAS_JOURS:-30}"
effacements="${SAUVEGARDE_EFFACEMENTS_DIR:-/effacements}"

taille_source() { rclone size --json "$1" 2>/dev/null | sed -n 's/.*"bytes":\([0-9]*\).*/\1/p' || true; }

# shellcheck disable=SC2329  # appelée via executer
sauvegarder_factures() {
  # --immutable : une différence sur un objet existant est une erreur, jamais un écrasement.
  rclone copy --immutable --stats-one-line -v \
    "garagefactures:${GARAGE_FACTURES_BUCKET}" "chiffre:factures"
}

# shellcheck disable=SC2329  # appelée via executer
sauvegarder_medias() {
  local date; date="$(date -u +%F)"
  rclone sync --backup-dir "chiffre:archive-medias/${date}" --stats-one-line -v \
    "garagemedias:${GARAGE_MEDIAS_BUCKET}" "chiffre:medias"
  rclone delete --min-age "${retention}d" "chiffre:archive-medias" || true
  rclone rmdirs --leave-root "chiffre:archive-medias" || true
}

# shellcheck disable=SC2329  # appelée via executer
sauvegarder_effacements() {
  [ -n "$(find "$effacements" -maxdepth 1 -name 'effacements-*.txt' -mmin -1560)" ] \
    || { log "effacements : aucune liste récente dans $effacements (effacements/exporter.sh)"; return 1; }
  rclone copy --immutable --include 'effacements-*.txt' --stats-one-line -v "$effacements" "chiffre:effacements" \
    || return 1
  rclone delete --min-age "${SAUVEGARDE_RETENTION_EFFACEMENTS_JOURS:-90}d" "chiffre:effacements" || true
}

executer() {
  local nom="$1" fonction="$2" source="$3" debut fin statut=1 octets=0
  local verrou="${SAUVEGARDE_VERROU_DIR:-/tmp}/sauvegarde-garage-${nom}.lock"
  exec 9>"$verrou"
  if ! flock -n 9; then
    log "$nom : une exécution est déjà en cours, abandon"
    return 0
  fi
  debut=$(date +%s)
  log "$nom : début"
  "$fonction" || statut=0
  fin=$(date +%s)
  octets="$(taille_source "$source")"
  ecrire_metriques "$nom" "$statut" "$((fin - debut))" "${octets:-0}"
  if [ "$statut" -eq 1 ]; then
    log "$nom : terminé"
    alerter ""
    return 0
  fi
  log "$nom : ÉCHEC"
  alerter "/fail"
  return 1
}

# Chaque jeu a sa propre sonde : SAUVEGARDE_ALERTE_URL_FACTURES / _MEDIAS prennent le pas sur SAUVEGARDE_ALERTE_URL.
code=0
case "$jeu" in
  factures|medias|effacements|tout) ;;
  *) echo "Usage : $0 factures|medias|effacements|tout" >&2; exit 2 ;;
esac
if [ "$jeu" = factures ] || [ "$jeu" = tout ]; then
  SAUVEGARDE_ALERTE_URL="${SAUVEGARDE_ALERTE_URL_FACTURES:-${SAUVEGARDE_ALERTE_URL:-}}" \
    executer factures sauvegarder_factures "garagefactures:${GARAGE_FACTURES_BUCKET}" || code=1
fi
if [ "$jeu" = medias ] || [ "$jeu" = tout ]; then
  SAUVEGARDE_ALERTE_URL="${SAUVEGARDE_ALERTE_URL_MEDIAS:-${SAUVEGARDE_ALERTE_URL:-}}" \
    executer medias sauvegarder_medias "garagemedias:${GARAGE_MEDIAS_BUCKET}" || code=1
fi
if [ "$jeu" = effacements ] || [ "$jeu" = tout ]; then
  SAUVEGARDE_ALERTE_URL="${SAUVEGARDE_ALERTE_URL_EFFACEMENTS:-${SAUVEGARDE_ALERTE_URL:-}}" \
    executer effacements sauvegarder_effacements "$effacements" || code=1
fi
exit "$code"
