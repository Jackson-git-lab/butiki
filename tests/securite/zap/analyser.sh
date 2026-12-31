#!/usr/bin/env bash
# Analyse la pile locale avec OWASP ZAP (voir docs/securite.md). La pile doit tourner, avec la boutique de
# démonstration décrite par le fichier donné.
#
#   ZAP_VERSION=2.17.1 tests/securite/zap/analyser.sh boutique.json dossier-des-rapports
#
# 1. Analyse passive (baseline) de la vitrine de la boutique.
# 2. Analyse active de l'API publique, à partir des contrats OpenAPI, sans session.
# Puis échec s'il reste une alerte de risque élevé. Les cibles sont fixes et locales : n'analyser que sa propre pile.
set -euo pipefail

: "${ZAP_VERSION:?ZAP_VERSION manquant}"
[ $# -eq 2 ] || { echo "Usage : $0 boutique.json dossier-des-rapports" >&2; exit 2; }

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
HERE="$ROOT/tests/securite/zap"
SHOP="$1"
OUT="$2"
IMAGE="zaproxy/zap-stable:$ZAP_VERSION"
SLUG="$(python3 -c 'import json, sys; print(json.load(open(sys.argv[1]))["slug"])' "$SHOP")"

mkdir -p "$OUT"
cp "$HERE/regles.tsv" "$OUT/"
chmod 777 "$OUT" # l'utilisateur du conteneur ZAP n'est pas celui de la machine

errors=0

# Code 2 : avertissements seulement. Le verdict est rendu par verifier.py sur les rapports.
zap() { # nom commande...
  local name="$1" status=0; shift
  echo "ZAP : $name"
  docker run --rm --network host --add-host "$SLUG.localhost:127.0.0.1" -v "$(cd "$OUT" && pwd):/zap/wrk:rw" \
    "$IMAGE" "$@" -c regles.tsv -I -J "$name.json" -r "$name.html" || status=$?
  if [ "$status" -ne 0 ] && [ "$status" -ne 2 ]; then
    echo "ZAP : $name a échoué (code $status)" >&2
    errors=1
  fi
}

zap vitrine zap-baseline.py -t "http://$SLUG.localhost:3000/" -m 5

for service in identity commerce payments; do
  python3 "$HERE/preparer-openapi.py" "$ROOT/contracts/openapi/$service.json" "$SHOP" "$OUT/openapi-$service.json"
  zap "api-$service" zap-api-scan.py -t "openapi-$service.json" -f openapi \
    -z "-config scanner.maxRuleDurationInMins=1 -config scanner.maxScanDurationInMins=10"
done

reports=("$OUT/vitrine.json" "$OUT/api-identity.json" "$OUT/api-commerce.json" "$OUT/api-payments.json")
status=0
python3 "$HERE/verifier.py" "$HERE/regles.tsv" "${reports[@]}" >"$OUT/resume.md" || status=$?
cat "$OUT/resume.md"
[ "$status" -eq 0 ] && [ "$errors" -eq 0 ]
