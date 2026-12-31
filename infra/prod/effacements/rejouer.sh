#!/usr/bin/env bash
# Rejoue les effacements après la restauration d'une sauvegarde, AVANT de rouvrir le trafic (Caddy arrêté).
# Restaurer une date ancienne fait revenir les personnes effacées depuis. Voir docs/exploitation/effacements.md.
#
# Usage : rejouer.sh [--plan]
#   --plan  affiche ce qui serait rejoué, sans rien lancer (ni Docker ni secrets)
#
# Lit tous les fichiers de BUTIKI_EFFACEMENTS (défaut /var/lib/butiki/effacements). Les effacements faits sont
# définitifs : ceux de tous les fichiers sont réunis. Les fermetures pas encore effacées et les demandes en cours
# peuvent avoir été annulées depuis : seul le fichier le plus récent compte.
# Sûr à relancer. Sort en erreur tant qu'il reste quelque chose à faire : ne pas rouvrir le trafic.
set -euo pipefail

dossier=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
sortie=${BUTIKI_EFFACEMENTS:-/var/lib/butiki/effacements}
# Taille des appels, et attente maximale de Commerce et d'Identité pour les comptes.
LOT=${BUTIKI_REJEU_LOT:-200}
DELAI=${BUTIKI_REJEU_DELAI:-600}
PAUSE=${BUTIKI_REJEU_PAUSE:-10}

# Jamais hérité du terminal : le redémarrage final doit refermer les routes de rejeu.
unset ERASURE_REPLAY_ENABLED
plan_seul=false
case ${1:-} in
  "") ;;
  --plan) plan_seul=true ;;
  *) echo "Usage : $0 [--plan]" >&2; exit 2 ;;
esac

# --- Lecture de la liste -------------------------------------------------------------------------
shopt -s nullglob
fichiers=("$sortie"/effacements-*.txt)
shopt -u nullglob
((${#fichiers[@]})) || { echo "Aucun fichier d'effacements dans $sortie : rien ne prouve qu'il n'y a rien à rejouer." >&2; exit 1; }
uuid='[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}'
date_utc='[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:.]+Z'
ligne_valide="^(compte $uuid|en-cours $uuid|client $uuid $uuid|(fermee|purgee) $uuid $date_utc|# butiki effacements 1|# fin)\$"
for f in "${fichiers[@]}"; do
  [[ $(tail -n 1 "$f") == "# fin" ]] || { echo "Fichier tronqué : $f" >&2; exit 1; }
  if grep -Evq "$ligne_valide" "$f"; then echo "Ligne inattendue dans $f" >&2; exit 1; fi
done
# Les noms portent la date : le dernier par ordre alphabétique est le plus récent.
recent=${fichiers[-1]}

tous() { cat "${fichiers[@]}" | { grep "^$1 " || true; } | sort -u; }
dernier() { { grep "^$1 " "$recent" || true; } | sort -u; }

comptes=$(tous compte | awk '{print $2}')
clients=$(tous client | awk '{print $2" "$3}')
# Une boutique effacée l'emporte sur la même boutique seulement fermée.
boutiques=$(
  { tous purgee; dernier fermee; } | awk '!vu[$2]++ {print $2" "$3" "($1 == "purgee" ? "true" : "false")}'
)
en_cours=$(dernier en-cours | awk '{print $2}')

compter() { [[ -z $1 ]] && echo 0 || grep -c . <<<"$1"; }
echo "À rejouer (${#fichiers[@]} fichier(s), le plus récent : $(basename "$recent")) :"
echo "  clients effacés : $(compter "$clients")"
echo "  boutiques fermées : $(compter "$boutiques")"
echo "  comptes supprimés : $(compter "$comptes")"
if [[ -n $en_cours ]]; then
  echo "Demandes de suppression en cours à la date de la liste, à vérifier à la main après le rejeu :"
  sed 's/^/  compte /' <<<"$en_cours"
fi
if $plan_seul; then exit 0; fi
if [[ -z $clients$boutiques$comptes ]]; then echo "Rien à rejouer."; exit 0; fi

# --- Services, trafic fermé ----------------------------------------------------------------------
# shellcheck source=../deploiement/lib.sh
source "$dossier/../deploiement/lib.sh"
preparer
[[ -z $(compose ps --status running --quiet caddy 2>/dev/null) ]] \
  || echec "Caddy tourne : arrêter le trafic avant de rejouer (compose stop caddy)"
couleur=$(lire_etat couleur)
couleur=${couleur:-bleu}
JETON=$(lire_secret INTERNAL_TOKEN)
[[ -n $JETON ]] || echec "INTERNAL_TOKEN manquant dans $ENV_FILE"
export JETON

demarrer_donnees
journal "Démarrage du jeu $couleur avec le rejeu activé"
ERASURE_REPLAY_ENABLED=true demarrer_jeu "$couleur" || echec "démarrage impossible"
# Quoi qu'il arrive, le jeu repart sans les routes de rejeu.
refermer() {
  journal "Redémarrage du jeu $couleur sans le rejeu"
  demarrer_jeu "$couleur" || journal "ERREUR : redémarrage impossible, les routes de rejeu sont encore ouvertes"
}
trap refermer EXIT
attendre_jeu "$couleur" || echec "jeu $couleur non prêt"

# Le secret passe par l'environnement du conteneur et le corps par l'entrée standard.
appeler() { # url corps
  # shellcheck disable=SC2016 # JETON est celle du conteneur.
  printf '%s' "$2" | docker run --rm -i -e JETON --network "$RESEAU" --entrypoint sh "$IMAGE_SONDE" -c \
    'wget -qO- -T 300 --header "X-Internal-Token: $JETON" --header "Content-Type: application/json" --post-data "$(cat)" "$0"' "$1"
}

champ() { # nom reponse
  local v
  v=$(sed -n "s/.*\"$1\":\([0-9][0-9]*\).*/\1/p" <<<"$2")
  [[ -n $v ]] || echec "réponse inattendue : $2"
  echo "$v"
}

# Envoie les lignes par lots. « format » transforme une ligne en élément JSON.
# Les réponses restent dans $reponses jusqu'à l'envoi suivant.
par_lots() { # url clé format lignes
  local url=$1 cle=$2 format=$3 lignes=$4 lot reponse
  : >"$reponses"
  [[ -n $lignes ]] || return 0
  while read -r lot; do
    reponse=$(appeler "$url" "{\"$cle\":[$lot]}") || echec "appel impossible : $url"
    journal "$cle : $reponse"
    printf '%s\n' "$reponse" >>"$reponses"
  done < <(awk "$format" <<<"$lignes" | awk -v n="$LOT" '
    { lot = lot (lot == "" ? "" : ",") $0 }
    NR % n == 0 { print lot; lot = "" }
    END { if (lot != "") print lot }')
}

reste=0
reponses=$(mktemp)
trap 'rm -f "$reponses"; refermer' EXIT
total() { # champ
  local somme=0 r
  while read -r r; do somme=$((somme + $(champ "$1" "$r"))); done <"$reponses"
  echo "$somme"
}

commerce="http://commerce-$couleur:8082/internal/privacy/replay"
identity="http://identity-$couleur:8081/internal/privacy/replay/accounts"

# Clients, puis boutiques, puis comptes : un compte ne s'efface qu'une fois ses boutiques effacées.
par_lots "$commerce/customers" customers '{printf "{\"shopId\":\"%s\",\"customerId\":\"%s\"}\n", $1, $2}' "$clients"
n=$(total pending)
((n == 0)) || { journal "$n client(s) non effacés (commande en cours ou échec)"; reste=1; }

par_lots "$commerce/shops" shops '{printf "{\"shopId\":\"%s\",\"closedAt\":\"%s\",\"purged\":%s}\n", $1, $2, $3}' "$boutiques"
n=$(total pending)
((n == 0)) || { journal "$n boutique(s) non effacées (commande en cours ou échec)"; reste=1; }

par_lots "$identity" accountIds '{printf "\"%s\"\n", $1}' "$comptes"
n=$(total refused)
((n == 0)) || { journal "$n compte(s) de l'équipe refusés : à traiter à la main"; reste=1; }

if [[ -n $comptes ]]; then
  fin=$(($(date +%s) + DELAI))
  while true; do
    par_lots "$identity/status" accountIds '{printf "\"%s\"\n", $1}' "$comptes"
    attente=$(total pending)
    bloques=$(total blocked)
    ((attente > 0 && $(date +%s) < fin)) || break
    sleep "$PAUSE"
  done
  ((attente == 0 && bloques == 0)) \
    || { journal "Comptes : $attente en attente, $bloques refusés (voir identity.privacy_requests)"; reste=1; }
fi

if ((reste)); then
  journal "Rejeu incomplet : ne pas rouvrir le trafic, corriger puis relancer"
  exit 1
fi
journal "Rejeu terminé : le trafic peut être rouvert"
