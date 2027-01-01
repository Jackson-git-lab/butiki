#!/usr/bin/env bash
# Restaure PostgreSQL depuis le dépôt pgBackRest dans un volume Docker.
#
# Usage : restaurer.sh --volume <volume> [--cible "2026-12-19 14:30:00+00"] [--stanza butiki]
#   --volume   volume qui recevra les données (doit être vide, ou arrêté : voir « Remise en route »)
#   --cible    instant visé (restauration à un instant donné) ; sans cible, jusqu'au dernier WAL
#
# Variables : PGBACKREST_REPO1_* (dépôt et clé de chiffrement ; lus par reglages.sh s'ils ne sont
# pas exportés), BUTIKI_POSTGRES_IMAGE (image construite depuis infra/prod/postgres, défaut
# butiki-postgres:16), BUTIKI_DOCKER_ARGS.
# Tout PGBACKREST_* présent dans l'environnement est transmis au conteneur, sans passer
# par la ligne de commande.
set -euo pipefail

image="${BUTIKI_POSTGRES_IMAGE:-butiki-postgres:16}"
stanza="butiki"
volume=""
cible=""

while [ $# -gt 0 ]; do
  case "$1" in
    --volume) volume="${2:?valeur manquante pour --volume}"; shift 2 ;;
    --cible)  cible="${2:?valeur manquante pour --cible}"; shift 2 ;;
    --stanza) stanza="${2:?valeur manquante pour --stanza}"; shift 2 ;;
    *) echo "Option inconnue : $1" >&2; exit 2 ;;
  esac
done
[ -n "$volume" ] || { echo "Usage : $0 --volume <volume> [--cible \"AAAA-MM-JJ HH:MM:SS+00\"]" >&2; exit 2; }

# Refuse d'écraser un volume utilisé par un conteneur en marche.
if [ -n "$(docker ps -q --filter "volume=$volume")" ]; then
  echo "Le volume $volume est utilisé par un conteneur en marche : arrêtez PostgreSQL d'abord." >&2
  exit 1
fi

# shellcheck source=reglages.sh
. "$(dirname "$0")/reglages.sh"

env_args=()
for nom in $(compgen -e | grep '^PGBACKREST_' || true); do
  env_args+=(-e "$nom")
done

restore_args=(--stanza="$stanza" --delta)
if [ -n "$cible" ]; then
  restore_args+=(--type=time "--target=$cible" --target-action=promote)
fi

docker volume create "$volume" >/dev/null
# Le volume appartient à postgres (uid de l'image) avant la restauration.
docker run --rm --user root --entrypoint sh -v "$volume:/var/lib/postgresql/data" "$image" \
  -c 'chown postgres:postgres /var/lib/postgresql/data && chmod 700 /var/lib/postgresql/data'
# BUTIKI_DOCKER_ARGS : options Docker en plus (ex. -v depot:/repo avec un dépôt local, pour les essais).
# shellcheck disable=SC2086
docker run --rm --user postgres --entrypoint pgbackrest ${BUTIKI_DOCKER_ARGS:-} \
  "${env_args[@]}" -v "$volume:/var/lib/postgresql/data" "$image" \
  "${restore_args[@]}" restore

echo "Restauration terminée dans le volume $volume."
echo "Démarrez PostgreSQL sur ce volume : il rejoue les WAL jusqu'à la cible puis s'ouvre."
