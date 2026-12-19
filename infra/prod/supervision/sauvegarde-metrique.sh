#!/bin/sh
# À appeler à la fin d'une sauvegarde PostgreSQL réussie :
#   sauvegarde-metrique.sh postgres
# Écrit la date dans le dossier lu par node-exporter (TEXTFILE_DIR). Écriture atomique.
set -eu
nom="${1:?usage: sauvegarde-metrique.sh <postgres|images>}"
dossier="${TEXTFILE_DIR:-/var/lib/butiki/metriques}"
mkdir -p "$dossier"
tmp="$(mktemp "$dossier/.sauvegarde_$nom.XXXXXX")"
printf '# TYPE butiki_backup_%s_last_success_timestamp_seconds gauge\nbutiki_backup_%s_last_success_timestamp_seconds %s\n' \
  "$nom" "$nom" "$(date +%s)" > "$tmp"
chmod 644 "$tmp"
mv "$tmp" "$dossier/sauvegarde_$nom.prom"
