#!/usr/bin/env bash
# Exporte le document OpenAPI de chaque service (springdoc, /v3/api-docs) dans contracts/openapi/,
# puis régénère le client TypeScript. Les services doivent tourner (ports de développement).
set -euo pipefail

cd "$(dirname "$0")/../.."
declare -A ports=([identity]=8081 [commerce]=8082 [payments]=8083)

for service in "${!ports[@]}"; do
  url="http://localhost:${ports[$service]}/v3/api-docs"
  echo "$service <- $url"
  # Sans "servers" (adresse locale de la machine), clés triées (ordre stable d'une exportation à l'autre) ; accents gardés.
  curl -fsS "$url" | python3 -c 'import json, sys
doc = json.load(sys.stdin)
doc.pop("servers", None)
print(json.dumps(doc, indent=2, ensure_ascii=False, sort_keys=True))' > "contracts/openapi/$service.json"
done

pnpm api:generate
