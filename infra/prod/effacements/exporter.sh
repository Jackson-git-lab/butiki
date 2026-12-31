#!/usr/bin/env bash
# Écrit la liste des identifiants effacés (comptes, clients, boutiques), sans aucune donnée personnelle, dans un
# fichier daté. La copie hors serveur est faite ensuite par garage-sauvegarde/sauvegarder.sh effacements.
# À lancer chaque jour (postgres/crontab), et avant toute restauration tant que la base répond encore.
# Voir docs/exploitation/effacements.md.
#
# Variables : BUTIKI_EFFACEMENTS (défaut /var/lib/butiki/effacements), BUTIKI_EFFACEMENTS_JOURS (conservation des
# fichiers, 90 jours), et celles de deploiement/lib.sh.
set -euo pipefail

dossier=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
# shellcheck source=../deploiement/lib.sh
source "$dossier/../deploiement/lib.sh"

sortie=${BUTIKI_EFFACEMENTS:-/var/lib/butiki/effacements}
conservation=${BUTIKI_EFFACEMENTS_JOURS:-90}

[[ -r $ENV_FILE ]] || { echo "Fichier de secrets illisible : $ENV_FILE (BUTIKI_ENV_FILE)" >&2; exit 1; }
# Lisible par le conteneur de la copie hors serveur, qui monte ce dossier.
(umask 022 && mkdir -p "$sortie")

# En superutilisateur, dans le conteneur : les comptes des services sont soumis à la Row-Level Security et ne
# verraient aucune ligne des boutiques.
requete() { # base fichier.sql
  # shellcheck disable=SC2016 # POSTGRES_USER est celle du conteneur.
  compose exec -T postgres sh -c 'exec psql -X -q -At -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$0"' "$1" <"$2"
}

tmp=$(mktemp "$sortie/.effacements.XXXXXX")
trap 'rm -f "$tmp"' EXIT
{
  echo "# butiki effacements 1"
  requete identity "$dossier/identity.sql"
  requete commerce "$dossier/commerce.sql"
  # Sans cette dernière ligne, le fichier est tronqué : rejouer.sh le refuse.
  echo "# fin"
} >"$tmp"
chmod 644 "$tmp"
fichier="$sortie/effacements-$(date -u +%Y%m%dT%H%M%SZ).txt"
mv "$tmp" "$fichier"
find "$sortie" -maxdepth 1 -name 'effacements-*.txt' -mtime "+$conservation" -delete
echo "$(($(wc -l <"$fichier") - 2)) identifiant(s) écrits dans $fichier"
