#!/usr/bin/env bash
# Fonctions communes à deployer.sh et retour-arriere.sh. À charger avec `source`, pas à lancer.

DOSSIER=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
COMPOSE_FILE="$DOSSIER/compose.yaml"
ETAT=${BUTIKI_ETAT:-/var/lib/butiki}
ENV_FILE=${BUTIKI_ENV_FILE:-/etc/butiki/butiki.env}
JOURNAL_FILE=${BUTIKI_JOURNAL:-$ETAT/deploiements.log}
# Secrets versionnés (chiffrés avec SOPS) et clé age privée du serveur qui les déchiffre.
SECRETS_CHIFFRES=${BUTIKI_SECRETS:-$DOSSIER/secrets/butiki.env.sops}
AGE_KEY=${BUTIKI_AGE_KEY:-/etc/butiki/age.key}
SECRETS_REMPLACES=false
# Délai maximal pour que tout un jeu soit prêt (démarrage Java + migrations Flyway).
DELAI_SANTE=${BUTIKI_DELAI_SANTE:-240}
# Temps pendant lequel l'ancien jeu reste en marche après la bascule (retour instantané possible).
DELAI_ANCIEN=${BUTIKI_DELAI_ANCIEN:-120}
# Image qui sert aux sondes : celle de Caddy, déjà présente sur le serveur (wget et nc de busybox).
IMAGE_SONDE=caddy:2.11-alpine
RESEAU=butiki

SERVICES_JAVA=(gateway identity commerce payments notifications)
BASES=(identity commerce payments notifications)
SERVICES_TOUS=(gateway identity commerce payments notifications vitrine backoffice admin landing)
# Services joints par Caddy, avec leur port : un fichier de /actif chacun.
SERVICES_CADDY=(gateway:8080 commerce:8082 vitrine:3000 backoffice:8080 admin:8080 landing:8080)

journal() {
  local ligne
  ligne="$(date -Is) [$$] $*"
  echo "$ligne"
  echo "$ligne" >>"$JOURNAL_FILE" 2>/dev/null || true
}

echec() {
  journal "ERREUR : $*"
  exit 1
}

autre_couleur() {
  [[ $1 == bleu ]] && echo vert || echo bleu
}

lire_etat() { # nom -> contenu ou rien
  [[ -f "$ETAT/$1" ]] && cat "$ETAT/$1" || true
}

ecrire_etat() { # nom valeur
  printf '%s\n' "$2" >"$ETAT/$1.tmp"
  mv "$ETAT/$1.tmp" "$ETAT/$1"
}

# Écrit le fichier de secrets à partir de sa version chiffrée, si le dépôt en fournit une.
# L'ancien contenu est mis de côté pour restaurer_secrets.
dechiffrer_secrets() {
  [[ -f $SECRETS_CHIFFRES ]] || return 0
  command -v sops >/dev/null || echec "sops est introuvable : impossible de déchiffrer $SECRETS_CHIFFRES"
  [[ -r $AGE_KEY ]] || echec "clé age illisible : $AGE_KEY (BUTIKI_AGE_KEY)"
  local tmp="$ENV_FILE.tmp"
  rm -f "$tmp"
  if ! (umask 077 && SOPS_AGE_KEY_FILE="$AGE_KEY" sops decrypt --input-type binary --output-type binary \
    "$SECRETS_CHIFFRES" >"$tmp") || [[ ! -s $tmp ]]; then
    rm -f "$tmp"
    echec "déchiffrement impossible : $SECRETS_CHIFFRES (le fichier de secrets en place est conservé)"
  fi
  if [[ -f $ENV_FILE ]] && ! cmp -s "$tmp" "$ENV_FILE"; then
    (umask 077 && cp "$ENV_FILE" "$ENV_FILE.precedent") || echec "copie de $ENV_FILE impossible"
    SECRETS_REMPLACES=true
  fi
  mv "$tmp" "$ENV_FILE" || echec "écriture de $ENV_FILE impossible"
  journal "Secrets déchiffrés dans $ENV_FILE"
}

# Remet les secrets d'avant le déchiffrement, quand le déploiement est abandonné.
restaurer_secrets() {
  $SECRETS_REMPLACES || return 0
  mv "$ENV_FILE.precedent" "$ENV_FILE"
  SECRETS_REMPLACES=false
  journal "Fichier de secrets précédent remis en place"
}

preparer() { # [--dechiffrer]
  command -v docker >/dev/null || { echo "docker est introuvable" >&2; exit 1; }
  mkdir -p "$ETAT/actif"
  # Un seul déploiement ou retour arrière à la fois.
  exec 9>"$ETAT/verrou"
  flock -n 9 || { echo "Un autre déploiement est en cours." >&2; exit 1; }
  if [[ ${1:-} == --dechiffrer ]]; then dechiffrer_secrets; fi
  [[ -r $ENV_FILE ]] || { echo "Fichier de secrets illisible : $ENV_FILE (BUTIKI_ENV_FILE)" >&2; exit 1; }
}

compose() {
  VERSION_BLEU=$(lire_etat version-bleu) VERSION_VERT=$(lire_etat version-vert) \
    BUTIKI_ENV_FILE="$ENV_FILE" BUTIKI_ETAT="$ETAT" \
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" "$@"
}

noms_couleur() { # couleur -> noms des services Compose du jeu
  local s
  for s in "${SERVICES_TOUS[@]}"; do echo "$s-$1"; done
}

demarrer_jeu() { # couleur [--pull]
  local couleur=$1 noms
  mapfile -t noms < <(noms_couleur "$couleur")
  if [[ ${2:-} == --pull ]]; then
    journal "Téléchargement des images du jeu $couleur"
    compose --profile "$couleur" pull --quiet "${noms[@]}" || return 1
  fi
  journal "Démarrage du jeu $couleur (version $(lire_etat "version-$couleur"))"
  compose --profile "$couleur" up -d --force-recreate --pull never "${noms[@]}"
}

arreter_jeu() { # couleur
  local noms
  mapfile -t noms < <(noms_couleur "$1")
  journal "Arrêt du jeu $1"
  compose --profile "$1" stop "${noms[@]}" >/dev/null 2>&1 || true
}

# Une passe de sondes sur tout le jeu, dans un conteneur éphémère du réseau interne.
# Affiche les services qui ne répondent pas.
sonder_jeu() { # couleur
  local couleur=$1 s script=""
  for s in "${SERVICES_JAVA[@]}"; do
    script+="wget -qO- -T 3 http://$s-$couleur:\$(port $s)/actuator/health/readiness 2>/dev/null | grep -q '\"status\":\"UP\"' || echo $s-$couleur;"
  done
  script+="nc -z -w 3 vitrine-$couleur 3000 || echo vitrine-$couleur;"
  for s in backoffice admin landing; do
    script+="wget -qO /dev/null -T 3 http://$s-$couleur:8080/ 2>/dev/null || echo $s-$couleur;"
  done
  docker run --rm --network "$RESEAU" --entrypoint sh "$IMAGE_SONDE" -c '
    port() { case $1 in gateway) echo 8080;; identity) echo 8081;; commerce) echo 8082;; payments) echo 8083;; notifications) echo 8084;; esac; }
    '"$script"
}

attendre_jeu() { # couleur
  local couleur=$1 debut manquants
  debut=$(date +%s)
  journal "Attente de la santé du jeu $couleur (au plus ${DELAI_SANTE} s, migrations comprises)"
  while true; do
    manquants=$(sonder_jeu "$couleur" 2>/dev/null | tr '\n' ' ') || manquants="sonde indisponible"
    if [[ -z ${manquants// /} ]]; then
      journal "Jeu $couleur en bonne santé"
      return 0
    fi
    if (($(date +%s) - debut > DELAI_SANTE)); then
      journal "Jeu $couleur non prêt après ${DELAI_SANTE} s : $manquants"
      return 1
    fi
    sleep 5
  done
}

journaux_jeu() { # couleur : dernières lignes, pour comprendre un échec
  local noms
  mapfile -t noms < <(noms_couleur "$1")
  compose --profile "$1" logs --no-color --tail 40 "${noms[@]}" 2>&1 | tail -n 200 >>"$JOURNAL_FILE" || true
  journal "Dernières lignes des conteneurs du jeu $1 ajoutées à $JOURNAL_FILE"
}

# Réécrit les fichiers lus par Caddy pour qu'ils désignent le jeu donné (écriture atomique).
ecrire_actif() { # couleur
  local couleur=$1 entree service port
  for entree in "${SERVICES_CADDY[@]}"; do
    service=${entree%%:*}
    port=${entree##*:}
    cat >"$ETAT/actif/$service.caddy.tmp" <<CADDY
reverse_proxy $service-$couleur:$port {
	# L'adresse du visiteur vue par Caddy, et elle seule : tout ce que le client a envoyé est écrasé.
	header_up X-Forwarded-For {client_ip}
	transport http {
		dial_timeout 3s
	}
}
CADDY
    mv "$ETAT/actif/$service.caddy.tmp" "$ETAT/actif/$service.caddy"
  done
}

actif_present() {
  local entree
  for entree in "${SERVICES_CADDY[@]}"; do
    [[ -f "$ETAT/actif/${entree%%:*}.caddy" ]] || return 1
  done
}

# Donne à Caddy la configuration courante, sans couper les connexions en cours.
# Au premier déploiement, Caddy n'existe pas encore : on le démarre.
recharger_caddy() {
  if [[ -n $(compose ps --status running --quiet caddy 2>/dev/null) ]]; then
    compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile --force
  else
    compose up -d caddy
  fi
}

demarrer_donnees() {
  journal "Vérification des services de données"
  # Sans recréation : une modification de leur configuration ne s'applique pas pendant un déploiement.
  compose up -d --no-recreate --wait postgres valkey rabbitmq garage
}

# Valeur d'une variable du fichier de secrets écrite sur une ligne (guillemets retirés), vide si absente.
lire_secret() { # nom
  local v
  v=$(sed -n "s/^$1=//p" "$ENV_FILE" | tail -n 1)
  v=${v%$'\r'}
  if [[ $v == \"*\" || $v == \'*\' ]]; then v=${v:1:${#v}-2}; fi
  printf '%s' "$v"
}

# psql en superutilisateur dans le conteneur ; le script SQL est lu sur l'entrée standard.
sql_admin() {
  # shellcheck disable=SC2016 # POSTGRES_USER est celle du conteneur.
  compose exec -T postgres sh -c 'exec psql -X -q -At -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres'
}

# Crée les comptes « <base>_app » qui manquent. Les rôles existants ne changent pas. Le mot de passe passe par
# l'entrée standard, jamais par la ligne de commande.
creer_comptes_base() {
  local base nom mdp
  # Tout vérifier avant de créer quoi que ce soit.
  for base in "${BASES[@]}"; do
    nom=DB_PASSWORD_${base^^}
    mdp=$(lire_secret "$nom")
    [[ -n $mdp ]] || { journal "$nom manquant dans $ENV_FILE"; return 1; }
    [[ $mdp =~ ^[A-Za-z0-9+/=_.-]+$ ]] \
      || { journal "$nom : caractères non pris en charge (openssl rand -base64 32)"; return 1; }
  done
  journal "Vérification des comptes de base des services"
  for base in "${BASES[@]}"; do
    mdp=$(lire_secret "DB_PASSWORD_${base^^}")
    sql_admin <<SQL || { journal "Création du compte ${base}_app impossible"; return 1; }
\set mdp '$mdp'
SELECT format('CREATE ROLE %I NOLOGIN', '$base')
  WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '$base') \gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L IN ROLE %I', '${base}_app', :'mdp', '$base')
  WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '${base}_app') \gexec
-- Les objets créés par le service (migrations comprises) appartiennent au rôle de la base.
ALTER ROLE ${base}_app SET role = '$base';
SQL
  done
}

# Ferme la connexion par les anciens comptes, une fois qu'aucun jeu ne les utilise plus.
retirer_anciens_acces() {
  local base liste connexions sans_compte
  liste=$(printf "'%s'," "${BASES[@]}")
  liste=${liste%,}
  sans_compte=$(sql_admin <<SQL
SELECT count(*) FROM unnest(ARRAY[$liste]) AS b
  WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = b || '_app' AND rolcanlogin);
SQL
  ) || { journal "PostgreSQL injoignable"; return 1; }
  [[ $sans_compte == 0 ]] || { journal "Comptes « _app » absents : déployer d'abord"; return 1; }
  connexions=$(sql_admin <<SQL
SELECT count(*) FROM pg_stat_activity WHERE usename IN ($liste);
SQL
  ) || { journal "PostgreSQL injoignable"; return 1; }
  [[ $connexions == 0 ]] \
    || { journal "$connexions connexion(s) ouverte(s) avec les anciens comptes : un jeu les utilise encore"; return 1; }
  for base in "${BASES[@]}"; do
    sql_admin <<<"ALTER ROLE $base NOLOGIN PASSWORD NULL;" || { journal "Fermeture du compte $base impossible"; return 1; }
  done
  journal "Anciens comptes fermés : DB_PASSWORD peut être retiré du fichier de secrets"
}

# Bascule le trafic vers $1 ; en cas d'échec, remet $2 (couleur précédente, éventuellement vide).
basculer() { # nouvelle précédente
  local nouvelle=$1 precedente=${2:-}
  journal "Bascule de Caddy vers le jeu $nouvelle"
  ecrire_actif "$nouvelle"
  if ! recharger_caddy; then
    journal "Rechargement de Caddy refusé"
    [[ -n $precedente ]] && { ecrire_actif "$precedente"; recharger_caddy || true; }
    return 1
  fi
  sleep 3
  if [[ -n $(sonder_jeu "$nouvelle" 2>/dev/null | tr -d ' \n') ]]; then
    journal "Le jeu $nouvelle ne répond plus après la bascule"
    [[ -n $precedente ]] && { ecrire_actif "$precedente"; recharger_caddy || true; }
    return 1
  fi
  return 0
}

# Surveille le jeu actif pendant le délai de grâce ; renvoie 1 s'il tombe.
surveiller() { # couleur
  local fin=$(($(date +%s) + DELAI_ANCIEN))
  journal "Ancien jeu conservé ${DELAI_ANCIEN} s, surveillance du nouveau"
  while (($(date +%s) < fin)); do
    sleep 10
    if [[ -n $(sonder_jeu "$1" 2>/dev/null | tr -d ' \n') ]]; then
      journal "Le jeu $1 est devenu malsain pendant la surveillance"
      return 1
    fi
  done
}
