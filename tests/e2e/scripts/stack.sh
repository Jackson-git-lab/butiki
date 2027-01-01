#!/usr/bin/env bash
# Démarre (ou arrête) la pile de développement complète pour les tests de bout en bout :
# dépendances Docker, faux Jèko, cinq services Java (jars déjà construits) et la vitrine Next.js.
#
#   scripts/stack.sh up     construit si besoin, démarre et attend que tout réponde
#   scripts/stack.sh up --dev   même chose, réglée pour le back-office et l'administration (pnpm dev:*)
#   scripts/stack.sh down   arrête les services lancés ici ; ajouter --volumes pour effacer aussi les données
#
# Prérequis : Java 21, Node 20+, pnpm, Docker. Journaux et PID dans tests/e2e/.stack/.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
STATE="$ROOT/tests/e2e/.stack"
DEV="$ROOT/infra/dev"
mkdir -p "$STATE"

# Valeurs de développement de infra/dev/.env.example, exportées pour les services.
load_env() {
  make -C "$DEV" env >/dev/null
  set -a
  # shellcheck disable=SC1091
  . "$DEV/.env"
  set +a
  # Les scénarios appellent la passerelle directement, sans le préfixe /api des applications web.
  export REFRESH_COOKIE_PATH=/auth
  if [ -n "${DEV_APPS:-}" ]; then
    export REFRESH_COOKIE_PATH=/api/auth ADMIN_ALLOWED_IPS="${ADMIN_ALLOWED_IPS:-127.0.0.1,::1}"
  fi
}

wait_for() { # nom url
  local name="$1" url="$2"
  for _ in $(seq 1 180); do
    if curl -fsS -o /dev/null "$url"; then echo "  $name prêt"; return 0; fi
    sleep 2
  done
  echo "  $name ne répond pas ($url), voir $STATE/$name.log" >&2
  return 1
}

start() { # nom commande...
  local name="$1"; shift
  if [ -f "$STATE/$name.pid" ] && kill -0 "$(cat "$STATE/$name.pid")" 2>/dev/null; then
    echo "  $name déjà lancé"; return
  fi
  # Le PID gardé est celui de la commande, pas d'un sous-shell : down() doit pouvoir l'arrêter.
  ( cd "$ROOT" || exit; nohup "$@" >"$STATE/$name.log" 2>&1 & echo $! >"$STATE/$name.pid" )
}

jar() { ls "$ROOT/services/$1/target/"*-SNAPSHOT.jar | grep -v '\.original$' | head -1; }

up() {
  load_env

  echo "Dépendances et faux Jèko"
  make -C "$DEV" up
  # Le faux Jèko envoie ses webhooks à Paiements, qui tourne sur cette machine (pas dans le conteneur).
  # Dans la CI, son image relit le cache Maven au lieu de tout retélécharger (Maven Central limite le débit).
  local compose_files=compose.yaml
  if [ -n "${CI:-}" ] && [ -d "$HOME/.m2/repository" ]; then compose_files=compose.yaml:compose.ci.yaml; fi
  COMPOSE_FILE="$compose_files" JEKO_SIM_WEBHOOK_URL="http://host.docker.internal:${PAYMENTS_PORT:-8083}" \
    make -C "$DEV" jeko

  if [ -z "$(ls "$ROOT/services/gateway/target/"*-SNAPSHOT.jar 2>/dev/null)" ] || [ -n "${E2E_REBUILD:-}" ]; then
    echo "Construction des services"
    "$ROOT/services/mvnw" -f "$ROOT/services/pom.xml" install -DskipTests -q
  fi

  echo "Services"
  # Cookies sans « Secure » : la pile tourne en HTTP. Limite de débit relevée (modifiable par l'environnement) : les scénarios enchaînent les appels.
  export COOKIE_SECURE=false RATE_LIMIT_PER_SECOND="${RATE_LIMIT_PER_SECOND:-200}" RATE_LIMIT_BURST="${RATE_LIMIT_BURST:-400}"
  export MAIL_PROVIDER=smtp ALLOWED_ORIGINS="http://localhost:3000"
  export JEKO_SIMULATOR=true JEKO_BASE_URL="http://localhost:${JEKO_SIM_PORT:-8090}"
  export JEKO_API_KEY_ID="$JEKO_SIM_PARTNER_KEY_ID" JEKO_API_KEY="$JEKO_SIM_PARTNER_KEY"
  export JEKO_FEE_CATALOG_ID=00000000-0000-4000-8000-000000000001
  export JEKO_WEBHOOK_URL=https://api.butiki.test/webhooks/jeko

  start identity java -jar "$(jar identity)"
  start commerce java -jar "$(jar commerce/app)"
  start payments java -jar "$(jar payments)"
  start notifications java -jar "$(jar notifications)"
  wait_for identity "http://localhost:8081/actuator/health"
  wait_for commerce "http://localhost:8082/actuator/health"
  wait_for payments "http://localhost:8083/actuator/health"
  wait_for notifications "http://localhost:8084/actuator/health"
  start gateway java -jar "$(jar gateway)"
  wait_for gateway "http://localhost:8080/actuator/health"

  echo "Vitrine"
  ( cd "$ROOT" && pnpm install --frozen-lockfile >/dev/null )
  if [ ! -d "$ROOT/apps/vitrine/.next" ] || [ -n "${E2E_REBUILD:-}" ]; then
    ( cd "$ROOT/apps/vitrine" && API_URL=http://localhost:8080 JEKO_SIMULATOR=true NEXT_PUBLIC_ROOT_DOMAIN=localhost pnpm build )
  fi
  start vitrine env API_URL=http://localhost:8080 JEKO_SIMULATOR=true NEXT_PUBLIC_ROOT_DOMAIN=localhost pnpm --filter @butiki/vitrine start
  wait_for vitrine "http://localhost:3000/"
  echo "Pile prête."
}

kill_tree() { # pid
  local child
  for child in $(pgrep -P "$1"); do kill_tree "$child"; done
  kill "$1" 2>/dev/null || true
}

down() {
  for pidfile in "$STATE"/*.pid; do
    [ -e "$pidfile" ] || continue
    # pnpm lance Next par plusieurs intermédiaires : on arrête toute la descendance.
    kill_tree "$(cat "$pidfile")"
    rm -f "$pidfile"
  done
  if [ "${2:-}" = "--volumes" ]; then make -C "$DEV" reset; else make -C "$DEV" down; fi
}

case "${1:-}" in
  up) if [ "${2:-}" = "--dev" ]; then DEV_APPS=1; fi; up ;;
  down) down "$@" ;;
  *) echo "Usage : $0 up [--dev] | down [--volumes]" >&2; exit 2 ;;
esac
