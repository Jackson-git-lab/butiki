#!/usr/bin/env bash
# Installe le bouncer pare-feu nftables CrowdSec sur l'hôte (Debian/Ubuntu), à lancer en root
# une fois l'agent démarré (docker compose ... up -d crowdsec). La clé d'API est créée ici et
# n'est écrite que dans /etc/crowdsec/bouncer.env (chmod 600).
set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then
  echo "À lancer en root." >&2; exit 1
fi
cd "$(dirname "$0")"
conteneur="${CROWDSEC_CONTENEUR:-butiki-securite-crowdsec-1}"

if ! command -v crowdsec-firewall-bouncer >/dev/null 2>&1; then
  curl -fsSL https://install.crowdsec.net | sh
  apt-get install -y crowdsec-firewall-bouncer-nftables
fi

install -d -m 755 /etc/crowdsec/bouncers
install -m 600 crowdsec/bouncer/crowdsec-firewall-bouncer.yaml /etc/crowdsec/bouncers/crowdsec-firewall-bouncer.yaml

if [ ! -f /etc/crowdsec/bouncer.env ]; then
  cle="$(docker exec "$conteneur" cscli bouncers add pare-feu-hote -o raw)"
  ( umask 077; printf 'CROWDSEC_BOUNCER_KEY=%s\n' "$cle" > /etc/crowdsec/bouncer.env )
fi

install -d /etc/systemd/system/crowdsec-firewall-bouncer.service.d
printf '[Service]\nEnvironmentFile=/etc/crowdsec/bouncer.env\n' \
  > /etc/systemd/system/crowdsec-firewall-bouncer.service.d/cle.conf
systemctl daemon-reload
systemctl enable --now crowdsec-firewall-bouncer
systemctl restart crowdsec-firewall-bouncer
echo "Bouncer actif. Vérifier : docker exec $conteneur cscli bouncers list"
