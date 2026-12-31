#!/usr/bin/env bash
# Comptes PostgreSQL des services : un compte « <base>_app » par base, avec son propre mot de passe
# (DB_PASSWORD_<BASE> du fichier de secrets), membre du rôle « <base> » qui reste propriétaire des objets.
#
#   comptes-base.sh                          crée les comptes manquants (deployer.sh le fait tout seul)
#   comptes-base.sh --retirer-anciens-acces  ferme la connexion par les anciens comptes « <base> »
#
# La création ne touche ni aux anciens comptes ni à leur mot de passe : le jeu en service continue de s'y
# connecter pendant le déploiement. Un compte existant n'est jamais modifié.
set -euo pipefail

# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

case ${1:-} in
  "") preparer; creer_comptes_base || echec "comptes de base non créés" ;;
  --retirer-anciens-acces) preparer; retirer_anciens_acces || echec "anciens accès conservés" ;;
  *) echo "usage : $0 [--retirer-anciens-acces]" >&2; exit 2 ;;
esac
