#!/usr/bin/env bash
# Liste des identifiants effacés (infra/prod/effacements) et son rejeu, sans docker : une fausse commande « docker »
# répond à sa place et note les appels. Les requêtes SQL sont vérifiées sur les vrais schémas par les tests de
# services (ErasureListTest).
#
#   tests/deploiement/effacements.sh
set -euo pipefail

racine=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
refuser() { if "$@" >/dev/null 2>&1; then echo "succès inattendu : $*" >&2; exit 1; fi; }
verifier() { echo "ok : $1"; }
contient() { grep -qF -- "$2" "$1" || { echo "absent de $1 : $2" >&2; cat "$1" >&2; exit 1; }; }

mkdir -p "$tmp/bin" "$tmp/etat" "$tmp/liste"
cat >"$tmp/bin/docker" <<'DOCKER'
#!/usr/bin/env bash
echo "docker $* [rejeu=${ERASURE_REPLAY_ENABLED:-}]" >>"$APPELS"
case "$*" in
  *"psql"*" identity") [[ -z ${PSQL_ECHEC:-} ]] || exit 1; printf 'compte %s\n' "$C1" ;;
  *"psql"*" commerce") printf 'client %s %s\n' "$S1" "$K1" ;;
  *"ps --status running --quiet caddy"*) echo "${CADDY:-}" ;;
  *"/replay/customers"*) cat >>"$CORPS"; echo '{"done":1,"pending":'"${EN_ATTENTE:-0}"',"absent":0}' ;;
  *"/replay/shops"*) cat >>"$CORPS"; echo '{"done":1,"pending":0,"absent":0}' ;;
  *"/replay/accounts/status"*) cat >/dev/null; echo '{"pending":0,"blocked":'"${BLOQUES:-0}"'}' ;;
  *"/replay/accounts"*) cat >>"$CORPS"; echo '{"started":1,"absent":0,"refused":0}' ;;
  # Sondes de santé : aucun service en panne.
  *) ;;
esac
DOCKER
printf '#!/usr/bin/env bash\n' >"$tmp/bin/flock"
chmod +x "$tmp/bin/docker" "$tmp/bin/flock"

C1=11111111-1111-1111-1111-111111111111
C2=22222222-2222-2222-2222-222222222222
S1=33333333-3333-3333-3333-333333333333
S2=44444444-4444-4444-4444-444444444444
S3=55555555-5555-5555-5555-555555555555
K1=66666666-6666-6666-6666-666666666666
export C1 S1 K1 PATH="$tmp/bin:$PATH" APPELS="$tmp/appels" CORPS="$tmp/corps"
export BUTIKI_ENV_FILE="$tmp/butiki.env" BUTIKI_ETAT="$tmp/etat" BUTIKI_EFFACEMENTS="$tmp/liste" BUTIKI_REJEU_PAUSE=0
printf 'INTERNAL_TOKEN=secret-de-test\n' >"$BUTIKI_ENV_FILE"
exporter="$racine/infra/prod/effacements/exporter.sh"
rejouer="$racine/infra/prod/effacements/rejouer.sh"

refuser "$rejouer" --plan
verifier "aucune liste : refus"

PSQL_ECHEC=1 refuser "$exporter"
[[ -z $(ls -A "$tmp/liste") ]]
verifier "base injoignable : aucun fichier, même partiel"

"$exporter" >/dev/null
fichier=$(echo "$tmp"/liste/effacements-*.txt)
[[ $(head -n 1 "$fichier") == "# butiki effacements 1" && $(tail -n 1 "$fichier") == "# fin" ]]
contient "$fichier" "compte $C1"
contient "$fichier" "client $S1 $K1"
[[ $(stat -c %a "$fichier") == 644 ]]
verifier "liste datée, complète et lisible par la copie hors serveur"

rm "$fichier"
ancien="$tmp/liste/effacements-20260101T013000Z.txt"
recent="$tmp/liste/effacements-20260102T013000Z.txt"
# S2 était fermée puis a rouvert ; S3 a été effacée ; la demande de C2 a été annulée.
printf '# butiki effacements 1\ncompte %s\nen-cours %s\nfermee %s 2025-12-01T10:00:00.000000Z\nfermee %s 2025-11-01T10:00:00.000000Z\n# fin\n' \
  "$C1" "$C2" "$S2" "$S3" >"$ancien"
printf '# butiki effacements 1\nclient %s %s\nfermee %s 2025-12-20T10:00:00.000000Z\npurgee %s 2025-11-01T10:00:00.000000Z\n# fin\n' \
  "$S1" "$K1" "$S1" "$S3" >"$recent"
: >"$APPELS"
"$rejouer" --plan >"$tmp/plan"
contient "$tmp/plan" "comptes supprimés : 1"
contient "$tmp/plan" "boutiques fermées : 2"
refuser grep -q "$C2" "$tmp/plan"
[[ ! -s $APPELS ]]
verifier "plan : effacements réunis, fermetures et demandes lues dans la liste la plus récente, rien de lancé"

printf '# butiki effacements 1\ncompte %s\n' "$C1" >"$tmp/liste/effacements-20260103T013000Z.txt"
refuser "$rejouer" --plan
printf '# butiki effacements 1\ncompte %s; drop table x\n# fin\n' "$C1" >"$tmp/liste/effacements-20260103T013000Z.txt"
refuser "$rejouer" --plan
rm "$tmp/liste/effacements-20260103T013000Z.txt"
verifier "fichier tronqué ou ligne inattendue : refus"

: >"$APPELS"
CADDY=abc refuser "$rejouer"
refuser grep -q replay "$APPELS"
verifier "trafic ouvert : refus"

: >"$APPELS"
: >"$CORPS"
"$rejouer" >"$tmp/rejeu"
contient "$CORPS" "{\"shopId\":\"$S1\",\"customerId\":\"$K1\"}"
contient "$CORPS" "{\"shopId\":\"$S3\",\"closedAt\":\"2025-11-01T10:00:00.000000Z\",\"purged\":true}"
contient "$CORPS" "\"purged\":false}"
refuser grep -q "$S2" "$CORPS"
contient "$CORPS" "{\"accountIds\":[\"$C1\"]}"
refuser grep -q secret-de-test "$APPELS"
# Ordre : clients, boutiques, comptes.
[[ $(grep -o 'replay/[a-z]*' "$APPELS" | uniq | tr '\n' ' ') == "replay/customers replay/shops replay/accounts " ]]
# Le jeu démarre avec le rejeu, puis repart sans.
[[ $(grep ' up -d --force-recreate' "$APPELS" | grep -o 'rejeu=[a-z]*' | tr '\n' ' ') == "rejeu=true rejeu= " ]]
verifier "rejeu dans l'ordre, secret hors de la ligne de commande, routes refermées"

EN_ATTENTE=1 refuser "$rejouer"
BLOQUES=1 BUTIKI_REJEU_DELAI=0 refuser "$rejouer"
verifier "effacement incomplet : sortie en erreur"

# Copie hors serveur, avec un faux rclone qui note ce qu'on lui demande.
cat >"$tmp/bin/rclone" <<'RCLONE'
#!/usr/bin/env bash
if [[ $1 == obscure ]]; then echo x; exit 0; fi
if [[ $1 == size ]]; then echo '{"bytes":1}'; exit 0; fi
echo "rclone $*" >>"$APPELS"
RCLONE
chmod +x "$tmp/bin/rclone"
garage="$racine/infra/prod/garage-sauvegarde"
export GARAGE_S3_ENDPOINT=x DISTANT_S3_ENDPOINT=x DISTANT_BUCKET=x DISTANT_ACCESS_KEY=x DISTANT_SECRET_KEY=x \
  SAUVEGARDE_CLE_CHIFFREMENT=x SAUVEGARDE_SEL_CHIFFREMENT=x SAUVEGARDE_VERROU_DIR="$tmp" SAUVEGARDE_EFFACEMENTS_DIR="$tmp/liste"
: >"$APPELS"
"$garage/sauvegarder.sh" effacements >/dev/null
contient "$APPELS" "copy --immutable --include effacements-*.txt --stats-one-line -v $tmp/liste chiffre:effacements"
contient "$APPELS" "delete --min-age 90d chiffre:effacements"
touch -d '2 days ago' "$tmp"/liste/effacements-*.txt
: >"$APPELS"
refuser "$garage/sauvegarder.sh" effacements
refuser grep -q copy "$APPELS"
verifier "copie hors serveur ; échec si aucune liste récente"

"$garage/restaurer.sh" effacements >/dev/null
contient "$APPELS" "copy --immutable --stats-one-line -v chiffre:effacements $tmp/liste"
verifier "récupération des listes"
