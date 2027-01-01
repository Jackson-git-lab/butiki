#!/usr/bin/env bash
# Vérifie la dernière sauvegarde : restauration dans un volume et un conteneur jetables,
# puis contrôle de flyway_schema_history et comptage des lignes des tables de chaque base.
# Usage : verifier-sauvegarde.sh [--cible "2026-12-19 14:30:00+00"]
# Variables : POSTGRES_USER (superutilisateur du cluster), PGBACKREST_REPO1_*,
# BUTIKI_POSTGRES_IMAGE, BUTIKI_DOCKER_ARGS (options Docker en plus, pour les essais), BUTIKI_DATABASES (défaut : identity commerce payments notifications),
# SAUVEGARDE_ALERTE_URL (sonde appelée en cas de succès, ou avec /fail).
# Sans POSTGRES_USER (cron), POSTGRES_USER et PGBACKREST_* sont lus dans le conteneur PostgreSQL en marche
# (BUTIKI_ENV_FILE et COMPOSE_FILES comme pour sauvegarder.sh).
set -euo pipefail

dossier="$(cd "$(dirname "$0")" && pwd)"
if [ -z "${POSTGRES_USER:-}" ]; then
  # shellcheck disable=SC2206  # COMPOSE_FILES : « -f a.yaml -f b.yaml », découpé volontairement
  compose=(docker compose ${COMPOSE_FILES:--f "$dossier/../compose.yaml"} --env-file "${BUTIKI_ENV_FILE:-/etc/butiki/butiki.env}")
  reglages="$("${compose[@]}" exec -T "${POSTGRES_SERVICE:-postgres}" env | grep -E '^(POSTGRES_USER|PGBACKREST_[A-Z0-9_]+)=')" || {
    echo "Réglages illisibles : le conteneur PostgreSQL doit tourner." >&2
    [ -z "${SAUVEGARDE_ALERTE_URL:-}" ] || curl -fsS -m 10 --retry 3 "${SAUVEGARDE_ALERTE_URL}/fail" >/dev/null || true
    exit 1
  }
  while IFS= read -r reglage; do export "${reglage?}"; done <<<"$reglages"
fi
image="${BUTIKI_POSTGRES_IMAGE:-butiki-postgres:16}"
bases="${BUTIKI_DATABASES:-identity commerce payments notifications}"
utilisateur="${POSTGRES_USER:?POSTGRES_USER est requis}"
suffixe="$(date +%s)-$$"
volume="butiki-verif-$suffixe"
conteneur="butiki-verif-$suffixe"
erreurs=0

nettoyer() {
  docker rm -f "$conteneur" >/dev/null 2>&1 || true
  docker volume rm "$volume" >/dev/null 2>&1 || true
}
alerter() {
  [ -n "${SAUVEGARDE_ALERTE_URL:-}" ] || return 0
  curl -fsS -m 10 --retry 3 "${SAUVEGARDE_ALERTE_URL}$1" >/dev/null || true
}
echec() { echo "ECHEC : $*" >&2; erreurs=$((erreurs + 1)); }
sql() { docker exec "$conteneur" psql -X -q -At -U "$utilisateur" -d "$1" -c "$2"; }

trap nettoyer EXIT
trap 'alerter /fail' ERR

"$dossier/restaurer.sh" --volume "$volume" "$@"

env_args=()
for nom in $(compgen -e | grep '^PGBACKREST_' || true); do
  env_args+=(-e "$nom")
done
# Sans archivage ni connexion extérieure : le conteneur ne fait que relire les données.
# shellcheck disable=SC2086
docker run -d --name "$conteneur" ${BUTIKI_DOCKER_ARGS:-} "${env_args[@]}" -v "$volume:/var/lib/postgresql/data" "$image" \
  postgres -c archive_mode=off -c listen_addresses='' >/dev/null

pret=0
for _ in $(seq 1 120); do
  if docker exec "$conteneur" pg_isready -q -U "$utilisateur" -d postgres \
     && [ "$(sql postgres 'select pg_is_in_recovery()')" = "f" ]; then
    pret=1; break
  fi
  sleep 2
done
if [ "$pret" -ne 1 ]; then
  docker logs --tail 30 "$conteneur" >&2 || true
  echo "PostgreSQL n'a pas fini la restauration à temps." >&2
  alerter /fail
  exit 1
fi

for base in $bases; do
  echo "== $base"
  existe="$(sql postgres "select count(*) from pg_database where datname = '$base'")"
  if [ "$existe" != "1" ]; then echo "base absente"; echec "base $base absente"; continue; fi

  schema_flyway="$(sql "$base" "select table_schema from information_schema.tables where table_name = 'flyway_schema_history' limit 1")"
  if [ -z "$schema_flyway" ]; then echec "$base : flyway_schema_history introuvable"; continue; fi
  migrations="$(sql "$base" "select count(*) from \"$schema_flyway\".flyway_schema_history")"
  en_echec="$(sql "$base" "select count(*) from \"$schema_flyway\".flyway_schema_history where success = false")"
  derniere="$(sql "$base" "select coalesce(max(version::int), 0) from \"$schema_flyway\".flyway_schema_history where version is not null")"
  echo "migrations : $migrations (dernière V$derniere, en échec : $en_echec)"
  [ "$migrations" -gt 0 ] || echec "$base : historique Flyway vide"
  [ "$en_echec" -eq 0 ] || echec "$base : migration en échec dans l'historique"

  # Lecture réelle de chaque table (comptage exact) : détecte aussi les pages illisibles.
  tables="$(sql "$base" "select schemaname || '.' || tablename from pg_tables where schemaname not in ('pg_catalog','information_schema') and tablename <> 'flyway_schema_history' order by 1")"
  total=0
  for table in $tables; do
    n="$(sql "$base" "select count(*) from $table")" || { echec "$base : lecture de $table impossible"; continue; }
    echo "  $table : $n"
    total=$((total + n))
  done
  echo "  total : $total lignes"
done

if [ "$erreurs" -gt 0 ]; then
  echo "Vérification en échec ($erreurs erreur(s))." >&2
  alerter /fail
  exit 1
fi
echo "Sauvegarde vérifiée."
alerter ""
