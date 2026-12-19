#!/bin/sh
# Prépare Garage après le premier démarrage : disposition du nœud, clés S3 et buckets (médias publics, factures privées).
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

# Factures : compartiment privé, avec sa propre clé qui ne donne accès à rien d'autre. Aucun site web n'y est activé.
if ! garage key info "$S3_INVOICES_ACCESS_KEY" >/dev/null 2>&1; then
  echo "Import de la clé S3 des factures"
  garage key import --yes -n butiki-invoices-dev "$S3_INVOICES_ACCESS_KEY" "$S3_INVOICES_SECRET_KEY"
fi

if ! garage bucket info "$S3_INVOICES_BUCKET" >/dev/null 2>&1; then
  echo "Création du bucket $S3_INVOICES_BUCKET"
  garage bucket create "$S3_INVOICES_BUCKET"
fi
garage bucket allow --read --write "$S3_INVOICES_BUCKET" --key "$S3_INVOICES_ACCESS_KEY"

echo "Garage prêt : buckets $S3_BUCKET et $S3_INVOICES_BUCKET sur http://localhost:${GARAGE_S3_PORT:-3900}"
