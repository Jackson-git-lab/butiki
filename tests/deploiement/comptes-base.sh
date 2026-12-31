#!/usr/bin/env bash
# Passage à un compte de base par service sur une installation existante, puis installation neuve, avec un vrai
# PostgreSQL jetable et les mêmes fonctions que le déploiement. Demande docker.
#
#   tests/deploiement/comptes-base.sh
set -euo pipefail

racine=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
tmp=$(mktemp -d)
ancien=butiki-essai-comptes-$$
neuf=butiki-essai-comptes-neuf-$$
trap 'docker rm -f "$ancien" "$neuf" >/dev/null 2>&1; rm -rf "$tmp"' EXIT
refuser() { if "$@" >/dev/null 2>&1; then echo "succès inattendu : $*" >&2; exit 1; fi; }
verifier() { echo "ok : $1"; }

demarrer() { # nom options...
  local nom=$1
  shift
  docker run -d --name "$nom" -e POSTGRES_USER=chef -e POSTGRES_PASSWORD=chef -e POSTGRES_DB=postgres \
    -e BUTIKI_DATABASES="identity commerce payments notifications" "$@" \
    -v "$racine/infra/dev/postgres/init-databases.sh:/docker-entrypoint-initdb.d/10-init-databases.sh:ro" \
    postgres:16-alpine >/dev/null
  # Le serveur d'initialisation n'écoute pas en TCP : une réponse signifie que les bases existent.
  for _ in $(seq 60); do
    if docker exec "$nom" pg_isready -q -h 127.0.0.1 -U chef 2>/dev/null; then return 0; fi
    sleep 1
  done
  docker logs "$nom" >&2
  return 1
}

# Connexion par le réseau du conteneur, donc avec vérification du mot de passe.
sql() { # conteneur compte mot-de-passe base requête
  docker exec -e PGPASSWORD="$3" "$1" sh -c 'psql -X -q -At -w -v ON_ERROR_STOP=1 -h "$(hostname -i)" -U "$1" -d "$2" -c "$3"' \
    _ "$2" "$4" "$5"
}

export BUTIKI_ENV_FILE="$tmp/butiki.env" BUTIKI_ETAT="$tmp"
printf 'DB_PASSWORD_IDENTITY=mdp/identity+1=\nDB_PASSWORD_COMMERCE="mdp-commerce"\n' >"$BUTIKI_ENV_FILE"
printf "DB_PASSWORD_PAYMENTS='mdp-payments'\nDB_PASSWORD_NOTIFICATIONS=mdp-notifications\n" >>"$BUTIKI_ENV_FILE"
# shellcheck source=../../infra/prod/deploiement/lib.sh
source "$racine/infra/prod/deploiement/lib.sh"
conteneur=$ancien
# Remplace « docker compose exec -T postgres ... » par le conteneur d'essai.
compose() { shift 3; docker exec -i "$conteneur" "$@"; }

demarrer "$ancien" -e BUTIKI_DB_PASSWORD=ancien
sql "$ancien" identity ancien identity "create schema identity; create table identity.t (n int); insert into identity.t values (1)"
refuser retirer_anciens_acces
verifier "anciens accès conservés tant que les nouveaux comptes manquent"

creer_comptes_base >/dev/null
creer_comptes_base >/dev/null
[[ $(sql "$ancien" identity ancien identity "select n from identity.t") == 1 ]]
[[ $(sql "$ancien" identity_app 'mdp/identity+1=' identity "select current_user || n from identity.t") == identity1 ]]
verifier "ancien et nouveau compte fonctionnent ensemble"

sql "$ancien" identity_app 'mdp/identity+1=' identity "alter table identity.t add column m int; create table identity.u (n int)"
[[ $(sql "$ancien" identity ancien identity "select tableowner from pg_tables where tablename = 'u'") == identity ]]
sql "$ancien" identity ancien identity "insert into identity.u values (1)"
verifier "objets du nouveau compte utilisables par l'ancien code"

refuser sql "$ancien" identity_app 'mdp/identity+1=' commerce "select 1"
refuser sql "$ancien" identity_app mdp-commerce identity "select 1"
sql "$ancien" commerce_app mdp-commerce commerce "select 1" >/dev/null
verifier "chaque compte n'ouvre que sa base, avec son propre mot de passe"

sql "$ancien" payments ancien payments "select pg_sleep(8)" >/dev/null &
sleep 2
refuser retirer_anciens_acces
wait
verifier "anciens accès conservés tant qu'une connexion les utilise"

retirer_anciens_acces >/dev/null
refuser sql "$ancien" identity ancien identity "select 1"
[[ $(sql "$ancien" identity_app 'mdp/identity+1=' identity "select count(*) from identity.u") == 1 ]]
creer_comptes_base >/dev/null
refuser sql "$ancien" identity ancien identity "select 1"
verifier "anciens accès fermés, nouveaux comptes intacts"

grep -v NOTIFICATIONS "$BUTIKI_ENV_FILE" >"$tmp/incomplet"
ENV_FILE="$tmp/incomplet" refuser creer_comptes_base
verifier "mot de passe manquant : refus"

demarrer "$neuf" -e BUTIKI_DB_PASSWORD_IDENTITY=neuf-identity -e BUTIKI_DB_PASSWORD_COMMERCE=neuf-commerce \
  -e BUTIKI_DB_PASSWORD_PAYMENTS=neuf-payments -e BUTIKI_DB_PASSWORD_NOTIFICATIONS=neuf-notifications
[[ $(sql "$neuf" payments_app neuf-payments payments "select current_user") == payments ]]
sql "$neuf" payments_app neuf-payments payments "create schema payments; create table payments.t (n int)"
refuser sql "$neuf" payments neuf-payments payments "select 1"
refuser sql "$neuf" payments_app neuf-payments identity "select 1"
verifier "installation neuve : comptes des services seulement"
