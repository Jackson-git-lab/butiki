#!/usr/bin/env bash
# Applique les règles nftables des serveurs dans des réseaux jetables et vérifie ce qui passe : un « serveur »,
# un « internet » (une adresse Cloudflare et une autre) et un « conteneur » derrière une redirection comme celle
# de Docker. Demande ansible-core, nft, ip et python3 ; ne touche pas au réseau de la machine.
#
#   tests/deploiement/parefeu.sh
set -euo pipefail

racine=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
# Root dans un réseau et un espace utilisateur neufs, sans droit sur la machine.
if [[ ${PAREFEU_ISOLE:-} != 1 ]]; then
  options=-n
  [[ $(id -u) -eq 0 ]] || options=-rn
  PAREFEU_ISOLE=1 exec unshare "$options" bash "$racine/tests/deploiement/parefeu.sh"
fi

tmp=$(mktemp -d)
pids=()
trap 'kill "${pids[@]}" 2>/dev/null || true; rm -rf "$tmp"' EXIT

cat >"$tmp/rendu.yml" <<YAML
- hosts: localhost
  gather_facts: false
  vars_files: ["$racine/infra/ansible/roles/firewall/defaults/main.yml"]
  vars:
    firewall_ssh_ports: ["22"]
  tasks:
    - ansible.builtin.template:
        src: "$racine/infra/ansible/roles/firewall/templates/nftables.conf.j2"
        dest: "$tmp/nftables.conf"
        mode: "0644"
YAML
ANSIBLE_LOCALHOST_WARNING=false ANSIBLE_INVENTORY_UNPARSED_WARNING=false \
  ansible-playbook -i localhost, -c local "$tmp/rendu.yml" >/dev/null

# Réseaux : chaque « sleep » garde le sien ouvert.
unshare -n sleep 300 & internet=$!
unshare -n sleep 300 & conteneur=$!
pids+=("$internet" "$conteneur")
sleep 1
dans() { local pid=$1; shift; nsenter -t "$pid" -n "$@"; }

ip link set lo up
ip link add public0 type veth peer name eth0 netns "$internet"
ip link add br-essai type veth peer name eth0 netns "$conteneur"
ip link set public0 up
ip link set br-essai up
dans "$internet" ip link set eth0 up
dans "$conteneur" ip link set eth0 up
# 104.16.0.0/13 est à Cloudflare, 198.51.100.0/24 est réservé à la documentation.
for reseau in 104.16.0 198.51.100; do
  ip addr add "$reseau.1/24" dev public0
  dans "$internet" ip addr add "$reseau.2/24" dev eth0
done
ip addr add 172.18.0.1/24 dev br-essai
dans "$conteneur" ip addr add 172.18.0.2/24 dev eth0
dans "$conteneur" ip route add default via 172.18.0.1
dans "$internet" ip route add 172.18.0.0/24 via 198.51.100.1
echo 1 >/proc/sys/net/ipv4/ip_forward

# Comme Docker : les ports publiés sont redirigés vers le conteneur.
nft -f - <<'NFT'
table ip essai_docker {
	chain redirection {
		type nat hook prerouting priority dstnat;
		iifname != "br-essai" tcp dport 80 dnat to 172.18.0.2:8080
		iifname != "br-essai" tcp dport 8081 dnat to 172.18.0.2:8080
	}
}
NFT
nft -f "$tmp/nftables.conf"
nft -f "$tmp/nftables.conf" # rejouable
nft list table ip essai_docker >/dev/null # les autres tables restent

ecouter() { # commande-préfixe... port
  "${@:1:$#-1}" python3 -c 'import socket, sys
s = socket.socket()
s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
s.bind(("0.0.0.0", int(sys.argv[1])))
s.listen()
while True:
    s.accept()[0].close()' "${!#}" &
  pids+=("$!")
}
ecouter env 22
ecouter env 443
ecouter env 5432
ecouter nsenter -t "$conteneur" -n 8080
ecouter nsenter -t "$internet" -n 9000
sleep 1

joindre() { # réseau source destination port
  dans "$1" timeout 3 python3 -c 'import socket, sys
socket.create_connection((sys.argv[2], int(sys.argv[3])), 1, (sys.argv[1], 0))' "$2" "$3" "$4" 2>/dev/null
}
erreurs=0
attendre() { # ouvert|fermé libellé réseau source destination port
  local attendu=$1 libelle=$2 resultat=fermé
  shift 2
  if joindre "$@"; then resultat=ouvert; fi
  if [[ $resultat == "$attendu" ]]; then
    echo "ok : $libelle ($attendu)"
  else
    echo "ÉCHEC : $libelle : $resultat au lieu de $attendu" >&2
    erreurs=$((erreurs + 1))
  fi
}

cf=104.16.0
autre=198.51.100
attendre ouvert "port publié 80 depuis Cloudflare" "$internet" $cf.2 $cf.1 80
attendre fermé "port publié 80 depuis une autre adresse" "$internet" $autre.2 $autre.1 80
attendre fermé "autre port publié, même depuis Cloudflare" "$internet" $cf.2 $cf.1 8081
attendre ouvert "443 de l'hôte depuis Cloudflare" "$internet" $cf.2 $cf.1 443
attendre fermé "443 de l'hôte depuis une autre adresse" "$internet" $autre.2 $autre.1 443
attendre fermé "conteneur visé directement, même depuis Cloudflare" "$internet" $cf.2 172.18.0.2 8080
attendre ouvert "SSH" "$internet" $autre.2 $autre.1 22
attendre fermé "port non ouvert de l'hôte" "$internet" $cf.2 $cf.1 5432
attendre ouvert "sortie d'un conteneur vers Internet" "$conteneur" 172.18.0.2 $autre.2 9000

exit "$((erreurs > 0))"
