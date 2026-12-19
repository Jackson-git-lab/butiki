#!/usr/bin/env bash
# Vérifie un échantillon aléatoire de factures du dépôt distant : déchiffrement, empreinte SHA-256
# enregistrée en base, en-tête %PDF et taille > 0. Sort en erreur au moindre écart.
# Usage : verifier.sh [taille_echantillon]   (20 par défaut)
# Source des empreintes, au choix :
#  - SAUVEGARDE_BASE_URL : chaîne de connexion PostgreSQL (lecture seule suffit) ; lit
#    subscriptions.invoices (pdf_key, pdf_sha256) pour les factures dont le PDF est posé ;
#  - VERIFIER_LISTE : fichier « <pdf_key> <sha256> » par ligne (export de la requête ci-dessus).
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=commun.sh
. ./commun.sh

n="${1:-20}"
case "$n" in ''|*[!0-9]*) echo "Usage : $0 [taille_echantillon]" >&2; exit 2 ;; esac
requete="select pdf_key || ' ' || pdf_sha256 from subscriptions.invoices where pdf_key is not null order by random() limit ${n}"

echantillon="$(mktemp)"
trap 'rm -f "$echantillon"' EXIT
if [ -n "${SAUVEGARDE_BASE_URL:-}" ]; then
  psql "$SAUVEGARDE_BASE_URL" -X -At -v ON_ERROR_STOP=1 -c "$requete" >"$echantillon"
elif [ -n "${VERIFIER_LISTE:-}" ]; then
  shuf -n "$n" "$VERIFIER_LISTE" >"$echantillon"
else
  echo "SAUVEGARDE_BASE_URL ou VERIFIER_LISTE est requis" >&2
  exit 2
fi
[ -s "$echantillon" ] || { log "aucune facture à vérifier"; exit 0; }

erreurs=0
verifiees=0
while read -r cle empreinte; do
  [ -n "$cle" ] || continue
  verifiees=$((verifiees + 1))
  # Une seule lecture déchiffrée : l'en-tête et l'empreinte portent sur les mêmes octets.
  tmp="$(mktemp)"
  if ! rclone cat "chiffre:factures/${cle}" >"$tmp"; then
    log "ABSENTE ou illisible : $cle"; erreurs=$((erreurs + 1)); rm -f "$tmp"; continue
  fi
  taille="$(stat -c %s "$tmp")"
  calculee="$(sha256sum "$tmp" | cut -d' ' -f1)"
  entete="$(head -c 4 "$tmp")"
  rm -f "$tmp"
  if [ "$taille" -le 0 ]; then log "VIDE : $cle"; erreurs=$((erreurs + 1)); continue; fi
  if [ "$entete" != "%PDF" ]; then log "EN-TÊTE PDF invalide : $cle"; erreurs=$((erreurs + 1)); continue; fi
  if [ "$calculee" != "$empreinte" ]; then
    log "EMPREINTE différente : $cle (attendue $empreinte, obtenue $calculee)"; erreurs=$((erreurs + 1)); continue
  fi
done <"$echantillon"

if [ "$erreurs" -gt 0 ]; then
  log "vérification en échec : $erreurs écart(s) sur $verifiees facture(s)"
  alerter "/fail"
  ecrire_metriques verification 0 0 0
  exit 1
fi
log "vérification réussie : $verifiees facture(s)"
alerter ""
ecrire_metriques verification 1 0 0
