#!/usr/bin/env bash
# Fonctions communes : déclaration des remotes rclone par variables d'environnement
# (aucun fichier de configuration, aucun secret sur disque), alerte et métriques.
# Chaque remote est défini ici et se lit comme un fichier rclone.conf.

set -euo pipefail

: "${GARAGE_S3_ENDPOINT:?GARAGE_S3_ENDPOINT manquant}"
: "${GARAGE_MEDIAS_BUCKET:=butiki-media}"
: "${GARAGE_FACTURES_BUCKET:=butiki-invoices}"
: "${DISTANT_S3_ENDPOINT:?DISTANT_S3_ENDPOINT manquant}"
: "${DISTANT_BUCKET:?DISTANT_BUCKET manquant}"
: "${DISTANT_ACCESS_KEY:?DISTANT_ACCESS_KEY manquant}"
: "${DISTANT_SECRET_KEY:?DISTANT_SECRET_KEY manquant}"
: "${SAUVEGARDE_CLE_CHIFFREMENT:?SAUVEGARDE_CLE_CHIFFREMENT manquant}"
: "${SAUVEGARDE_SEL_CHIFFREMENT:?SAUVEGARDE_SEL_CHIFFREMENT manquant}"

# Garage : une clé par compartiment (les médias et les factures n'ont pas les mêmes droits).
export RCLONE_CONFIG_GARAGEMEDIAS_TYPE=s3
export RCLONE_CONFIG_GARAGEMEDIAS_PROVIDER=Other
export RCLONE_CONFIG_GARAGEMEDIAS_ENDPOINT="$GARAGE_S3_ENDPOINT"
export RCLONE_CONFIG_GARAGEMEDIAS_REGION="${GARAGE_S3_REGION:-garage}"
export RCLONE_CONFIG_GARAGEMEDIAS_ACCESS_KEY_ID="${GARAGE_MEDIAS_ACCESS_KEY:-}"
export RCLONE_CONFIG_GARAGEMEDIAS_SECRET_ACCESS_KEY="${GARAGE_MEDIAS_SECRET_KEY:-}"
export RCLONE_CONFIG_GARAGEMEDIAS_NO_CHECK_BUCKET=true

export RCLONE_CONFIG_GARAGEFACTURES_TYPE=s3
export RCLONE_CONFIG_GARAGEFACTURES_PROVIDER=Other
export RCLONE_CONFIG_GARAGEFACTURES_ENDPOINT="$GARAGE_S3_ENDPOINT"
export RCLONE_CONFIG_GARAGEFACTURES_REGION="${GARAGE_S3_REGION:-garage}"
export RCLONE_CONFIG_GARAGEFACTURES_ACCESS_KEY_ID="${GARAGE_FACTURES_ACCESS_KEY:-}"
export RCLONE_CONFIG_GARAGEFACTURES_SECRET_ACCESS_KEY="${GARAGE_FACTURES_SECRET_KEY:-}"
export RCLONE_CONFIG_GARAGEFACTURES_NO_CHECK_BUCKET=true

# Dépôt distant (Backblaze B2 ou Cloudflare R2 via l'API S3), puis couche de chiffrement côté client.
export RCLONE_CONFIG_DISTANT_TYPE=s3
export RCLONE_CONFIG_DISTANT_PROVIDER="${DISTANT_PROVIDER:-Other}"
export RCLONE_CONFIG_DISTANT_ENDPOINT="$DISTANT_S3_ENDPOINT"
export RCLONE_CONFIG_DISTANT_REGION="${DISTANT_S3_REGION:-}"
export RCLONE_CONFIG_DISTANT_ACCESS_KEY_ID="$DISTANT_ACCESS_KEY"
export RCLONE_CONFIG_DISTANT_SECRET_ACCESS_KEY="$DISTANT_SECRET_KEY"
export RCLONE_CONFIG_DISTANT_NO_CHECK_BUCKET=true

export RCLONE_CONFIG_CHIFFRE_TYPE=crypt
export RCLONE_CONFIG_CHIFFRE_REMOTE="distant:${DISTANT_BUCKET}"
export RCLONE_CONFIG_CHIFFRE_FILENAME_ENCRYPTION=standard
export RCLONE_CONFIG_CHIFFRE_DIRECTORY_NAME_ENCRYPTION=true
RCLONE_CONFIG_CHIFFRE_PASSWORD="$(rclone obscure "$SAUVEGARDE_CLE_CHIFFREMENT")"
RCLONE_CONFIG_CHIFFRE_PASSWORD2="$(rclone obscure "$SAUVEGARDE_SEL_CHIFFREMENT")"
export RCLONE_CONFIG_CHIFFRE_PASSWORD RCLONE_CONFIG_CHIFFRE_PASSWORD2

# Réglages communs : peu de parallélisme pour rester léger sur le VPS.
export RCLONE_TRANSFERS="${RCLONE_TRANSFERS:-4}"
export RCLONE_CHECKERS="${RCLONE_CHECKERS:-8}"
export RCLONE_RETRIES="${RCLONE_RETRIES:-3}"

log() { printf '%s %s\n' "$(date -u +%FT%TZ)" "$*"; }

alerter() {
  [ -n "${SAUVEGARDE_ALERTE_URL:-}" ] || return 0
  curl -fsS -m 10 --retry 3 "${SAUVEGARDE_ALERTE_URL}$1" >/dev/null || true
}

# ecrire_metriques jeu statut durée octets : fichier lisible par le collecteur textfile de node-exporter.
# Un fichier par jeu de données, remplacé de façon atomique.
ecrire_metriques() {
  local jeu="$1" statut="$2" duree="$3" octets="$4" dir="${SAUVEGARDE_METRIQUES_DIR:-}"
  [ -n "$dir" ] || return 0
  local cible="$dir/sauvegarde_garage_${jeu}.prom" tmp
  tmp="$(mktemp "$dir/.sauvegarde_garage_${jeu}.XXXXXX")"
  {
    echo "# HELP butiki_sauvegarde_garage_succes 1 si la dernière exécution a réussi, 0 sinon"
    echo "# TYPE butiki_sauvegarde_garage_succes gauge"
    echo "butiki_sauvegarde_garage_succes{jeu=\"$jeu\"} $statut"
    echo "# HELP butiki_sauvegarde_garage_derniere_execution_timestamp_seconds Fin de la dernière exécution"
    echo "# TYPE butiki_sauvegarde_garage_derniere_execution_timestamp_seconds gauge"
    echo "butiki_sauvegarde_garage_derniere_execution_timestamp_seconds{jeu=\"$jeu\"} $(date +%s)"
    if [ "$statut" -eq 1 ]; then
      echo "# HELP butiki_sauvegarde_garage_derniere_reussite_timestamp_seconds Fin de la dernière exécution réussie"
      echo "# TYPE butiki_sauvegarde_garage_derniere_reussite_timestamp_seconds gauge"
      echo "butiki_sauvegarde_garage_derniere_reussite_timestamp_seconds{jeu=\"$jeu\"} $(date +%s)"
    fi
    echo "# HELP butiki_sauvegarde_garage_duree_secondes Durée de la dernière exécution"
    echo "# TYPE butiki_sauvegarde_garage_duree_secondes gauge"
    echo "butiki_sauvegarde_garage_duree_secondes{jeu=\"$jeu\"} $duree"
    echo "# HELP butiki_sauvegarde_garage_octets Taille du jeu côté source à la dernière exécution"
    echo "# TYPE butiki_sauvegarde_garage_octets gauge"
    echo "butiki_sauvegarde_garage_octets{jeu=\"$jeu\"} $octets"
  } >"$tmp"
  chmod 0644 "$tmp"
  mv "$tmp" "$cible"
}
