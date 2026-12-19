#!/usr/bin/env bash
# Génère crowdsec/parsers/liste-blanche.yaml à partir de LISTE_BLANCHE_IP (.env).
# Les adresses locales et privées (réseau Docker, sonde interne) sont toujours exclues du bannissement.
# À relancer à chaque changement de LISTE_BLANCHE_IP, puis redémarrer l'agent.
set -euo pipefail

cd "$(dirname "$0")"
# Lecture de la seule variable utile (sans exécuter .env)
if [ -z "${LISTE_BLANCHE_IP:-}" ] && [ -f .env ]; then
  LISTE_BLANCHE_IP="$(grep -E '^LISTE_BLANCHE_IP=' .env | tail -1 | cut -d= -f2- | tr -d '"')"
fi

ips=('127.0.0.1' '::1')
plages=('10.0.0.0/8' '172.16.0.0/12' '192.168.0.0/16')
IFS=',' read -ra entrees <<< "${LISTE_BLANCHE_IP:-}"
for e in "${entrees[@]}"; do
  e="${e//[[:space:]]/}"
  [ -z "$e" ] && continue
  if ! [[ "$e" =~ ^[0-9A-Fa-f:.]+(/[0-9]{1,3})?$ ]]; then
    echo "Adresse invalide dans LISTE_BLANCHE_IP : $e" >&2
    exit 1
  fi
  if [[ "$e" == */* ]]; then plages+=("$e"); else ips+=("$e"); fi
done

sortie=crowdsec/parsers/liste-blanche.yaml
mkdir -p "$(dirname "$sortie")"
{
  echo "# Fichier généré par generer-liste-blanche.sh : ne pas modifier à la main."
  echo "name: butiki/liste-blanche"
  echo "description: Adresses jamais bannies"
  echo "whitelist:"
  echo "  reason: adresses du propriétaire, de la supervision et du réseau interne"
  echo "  ip:"
  printf '    - "%s"\n' "${ips[@]}"
  echo "  cidr:"
  printf '    - "%s"\n' "${plages[@]}"
} > "$sortie"
echo "Liste blanche écrite dans $sortie"
