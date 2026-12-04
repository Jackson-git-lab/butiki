#!/bin/sh
# Prépare Garage après le premier démarrage : disposition du nœud, clé S3 et bucket des médias.
# Idempotent : peut être relancé sans effet de bord.
set -eu
cd "$(dirname "$0")/.."
. ./.env

garage() { docker compose exec -T garage /garage "$@"; }

node_id=$(garage node id -q | cut -d@ -f1)

if garage layout show | grep -q "No nodes currently have a role"; then
  echo "Attribution d'un rôle au nœud $node_id"
  garage layout assign -z dev -c 1G "$node_id"
  garage layout apply --version 1
fi

if ! garage key info "$S3_ACCESS_KEY" >/dev/null 2>&1; then
  echo "Import de la clé S3 de développement"
  garage key import --yes -n butiki-dev "$S3_ACCESS_KEY" "$S3_SECRET_KEY"
fi

if ! garage bucket info "$S3_BUCKET" >/dev/null 2>&1; then
  echo "Création du bucket $S3_BUCKET"
  garage bucket create "$S3_BUCKET"
fi
garage bucket allow --read --write --owner "$S3_BUCKET" --key "$S3_ACCESS_KEY"

echo "Garage prêt : bucket $S3_BUCKET sur http://localhost:${GARAGE_S3_PORT:-3900}"
