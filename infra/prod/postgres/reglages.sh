#!/usr/bin/env bash
# Réglages pgBackRest des scripts de restauration, à inclure avec « . » (jamais lancé seul).
# Sans PGBACKREST_REPO1_* dans l'environnement (serveur de production, cron), POSTGRES_USER et
# PGBACKREST_* sont ceux que Docker Compose donne au service PostgreSQL, qu'il tourne ou non.
# BUTIKI_ENV_FILE et COMPOSE_FILES comme pour sauvegarder.sh.
# Avec des variables exportées (machine jetable, sans fichier de secrets), seules les valeurs
# par défaut du Compose sont ajoutées.

if ! compgen -e | grep '^PGBACKREST_REPO1_' >/dev/null; then
  # shellcheck disable=SC2206  # COMPOSE_FILES : « -f a.yaml -f b.yaml », découpé volontairement
  compose=(docker compose ${COMPOSE_FILES:--f "$(dirname "${BASH_SOURCE[0]}")/../compose.yaml"}
    --env-file "${BUTIKI_ENV_FILE:-/etc/butiki/butiki.env}")
  reglages="$("${compose[@]}" run --rm --no-deps -T --entrypoint env "${POSTGRES_SERVICE:-postgres}" </dev/null \
    | grep -E '^(POSTGRES_USER|PGBACKREST_[A-Z0-9_]+)=')" || {
    echo "Réglages de sauvegarde illisibles : vérifiez le fichier de secrets (BUTIKI_ENV_FILE) ou exportez PGBACKREST_REPO1_*." >&2
    return 1
  }
  while IFS= read -r reglage; do export "${reglage?}"; done <<<"$reglages"
fi
if [ -n "${PGBACKREST_REPO1_S3_BUCKET:-}" ]; then
  export PGBACKREST_REPO1_TYPE="${PGBACKREST_REPO1_TYPE:-s3}"
  export PGBACKREST_REPO1_PATH="${PGBACKREST_REPO1_PATH:-/butiki}"
fi
