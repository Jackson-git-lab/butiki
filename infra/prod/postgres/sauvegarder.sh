#!/usr/bin/env bash
# Lance une opération pgBackRest dans le conteneur PostgreSQL de production.
# Usage : sauvegarder.sh init | full | diff | info | check
# Si SAUVEGARDE_ALERTE_URL est défini (sonde de type healthchecks), elle est appelée
# à la fin (succès) ou avec /fail (échec). Une sauvegarde réussie écrit aussi sa date pour la
# supervision (infra/prod/supervision/sauvegarde-metrique.sh, dossier TEXTFILE_DIR).
# Variables : BUTIKI_ENV_FILE (défaut /etc/butiki/butiki.env), COMPOSE_FILES (défaut : le Compose de production).
set -euo pipefail

operation="${1:-}"
service="${POSTGRES_SERVICE:-postgres}"
dossier="$(cd "$(dirname "$0")" && pwd)"
# shellcheck disable=SC2206  # COMPOSE_FILES : « -f a.yaml -f b.yaml », découpé volontairement
compose=(docker compose ${COMPOSE_FILES:--f "$dossier/../compose.yaml"} --env-file "${BUTIKI_ENV_FILE:-/etc/butiki/butiki.env}")

pgbackrest() {
  "${compose[@]}" exec -T -u postgres "$service" pgbackrest --stanza=butiki "$@"
}

alerter() {
  [ -n "${SAUVEGARDE_ALERTE_URL:-}" ] || return 0
  curl -fsS -m 10 --retry 3 "${SAUVEGARDE_ALERTE_URL}$1" >/dev/null || true
}

case "$operation" in
  init)  pgbackrest stanza-create && pgbackrest check ;;
  full)  pgbackrest --type=full backup ;;
  diff)  pgbackrest --type=diff backup ;;
  info)  pgbackrest info ;;
  check) pgbackrest check ;;
  *) echo "Usage : $0 init|full|diff|info|check" >&2; exit 2 ;;
esac && status=0 || status=$?

case "$operation" in
  full|diff)
    if [ "$status" -eq 0 ]; then
      "$dossier/../supervision/sauvegarde-metrique.sh" postgres || true
      alerter ""
    else
      alerter "/fail"
    fi ;;
esac
exit "$status"
