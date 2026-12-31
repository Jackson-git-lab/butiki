#!/usr/bin/env bash
# Test de charge de la vitrine et de l'API publique (voir docs/charge.md).
#
#   tests/charge/run.sh [navigation|panier|commande|mix]     (mix par défaut)
#
# Démarre la pile locale (tests/e2e/scripts/stack.sh), crée la boutique de test avec le seed de la recette,
# lance k6 et écrit le résumé dans tests/charge/resultats/. La pile reste allumée si KEEP_STACK=1.
# Variables : TARGET_RPS (150), DURATION (2m), RAMP_UP (30s), P95_READ_MS (500), P95_WRITE_MS (1000),
# MAX_ERROR_RATE (0.01), SHARE_CART (15), SHARE_ORDER (5), CHARGE_STOCK (stock par produit).
# Prérequis : ceux de la pile (Java 21, Node 20+, pnpm, Docker) et k6 (https://grafana.com/docs/k6/latest/set-up/install-k6/).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CHARGE="$ROOT/tests/charge"
SCENARIO="${1:-mix}"
RESULTS="$CHARGE/resultats"
DATA="$CHARGE/.donnees/boutique.json"

command -v k6 >/dev/null || { echo "k6 est introuvable : voir docs/charge.md pour l'installer." >&2; exit 2; }
mkdir -p "$RESULTS"

# Le test part d'une seule adresse IP : on relève la limite de débit de la passerelle pour ne mesurer que le serveur.
export RATE_LIMIT_PER_SECOND="${RATE_LIMIT_PER_SECOND:-2000}" RATE_LIMIT_BURST="${RATE_LIMIT_BURST:-4000}"
# De même pour les nouveaux paniers.
export CART_CREATIONS_PER_HOUR="${CART_CREATIONS_PER_HOUR:-1000000}"

cleanup() { [ -n "${KEEP_STACK:-}" ] || "$ROOT/tests/e2e/scripts/stack.sh" down; }
trap cleanup EXIT

"$ROOT/tests/e2e/scripts/stack.sh" up

echo "Données de test"
( cd "$ROOT" && pnpm install --frozen-lockfile >/dev/null )
CHARGE_DATA="$DATA" pnpm --filter @butiki/e2e exec playwright test -c charge/seed.config.ts

echo "k6 : $SCENARIO"
k6 run \
  -e SCENARIO="$SCENARIO" \
  -e DATA_FILE="$DATA" \
  -e RESULTS_DIR="$RESULTS" \
  ${API_URL:+-e API_URL="$API_URL"} \
  ${VITRINE_URL:+-e VITRINE_URL="$VITRINE_URL"} \
  "$CHARGE/charge.js"
