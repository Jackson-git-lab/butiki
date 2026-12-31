#!/usr/bin/env bash
# Chiffrement et déchiffrement des secrets par les scripts de déploiement, avec des clés jetables,
# des valeurs factices et un faux docker. Demande sops, age-keygen et flock.
#
#   tests/deploiement/secrets.sh
set -euo pipefail

racine=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
refuser() { if "$@"; then echo "succès inattendu : $*" >&2; exit 1; fi; }

mkdir "$tmp/bin" "$tmp/etc" "$tmp/etat"
printf '#!/bin/sh\ncase "$*" in *" pull "*) exit 1 ;; esac\n' >"$tmp/bin/docker"
chmod +x "$tmp/bin/docker"
export PATH="$tmp/bin:$PATH"

age-keygen -o "$tmp/age.key" 2>/dev/null
age-keygen -o "$tmp/autre.key" 2>/dev/null
printf 'JEKO_API_KEY=factice\nJWT_SIGNING_KEY="ligne 1\nligne 2"\n' >"$tmp/clair"
printf 'DB_PASSWORD_%s=factice\n' IDENTITY COMMERCE PAYMENTS NOTIFICATIONS >>"$tmp/clair"
sops --config /dev/null encrypt --age "$(age-keygen -y "$tmp/age.key")" \
  --input-type binary --output-type binary "$tmp/clair" >"$tmp/chiffre.sops"
refuser grep -q factice "$tmp/chiffre.sops"

export BUTIKI_ENV_FILE="$tmp/etc/butiki.env" BUTIKI_ETAT="$tmp/etat"
export BUTIKI_SECRETS="$tmp/chiffre.sops" BUTIKI_AGE_KEY="$tmp/age.key"

verifier() { echo "ok : $1"; }
deployer() { "$racine/infra/prod/deploiement/deployer.sh" v0.0.0 >"$tmp/sortie" 2>&1; }
dechiffrer() { bash -c 'source "$1"; preparer --dechiffrer' _ "$racine/infra/prod/deploiement/lib.sh"; }

dechiffrer >/dev/null
cmp "$tmp/clair" "$BUTIKI_ENV_FILE"
[[ $(stat -c %a "$BUTIKI_ENV_FILE") == 600 ]]
verifier "fichier déchiffré à l'identique, droits 600"

printf 'ancien=1\n' >"$BUTIKI_ENV_FILE"
BUTIKI_AGE_KEY="$tmp/autre.key" refuser deployer
grep -q "déchiffrement impossible" "$tmp/sortie"
[[ $(cat "$BUTIKI_ENV_FILE") == ancien=1 && ! -e $BUTIKI_ENV_FILE.tmp ]]
verifier "mauvaise clé : arrêt, fichier en place conservé"

refuser deployer
grep -q "précédent remis en place" "$tmp/sortie"
[[ $(cat "$BUTIKI_ENV_FILE") == ancien=1 && ! -e $BUTIKI_ENV_FILE.precedent ]]
verifier "déploiement en échec : secrets précédents remis"

BUTIKI_SECRETS="$tmp/absent" refuser deployer
refuser grep -q "Secrets déchiffrés" "$tmp/sortie"
[[ $(cat "$BUTIKI_ENV_FILE") == ancien=1 ]]
verifier "sans fichier chiffré : fichier du serveur inchangé"
