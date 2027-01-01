#!/usr/bin/env bash
# Exercice de reprise après sinistre, À LANCER SUR UNE MACHINE JETABLE (jamais en production).
#
# Étapes : restaure la dernière sauvegarde pgBackRest dans un volume et un PostgreSQL temporaires
# (instant optionnel), restaure un échantillon de Garage depuis le dépôt rclone chiffré dans un
# dossier temporaire, contrôle l'intégrité, affiche le RTO et le RPO mesurés, puis nettoie.
# Rien n'est écrit dans Garage ni dans le dépôt de sauvegarde : les accès sont en lecture.
#
# Usage : restore-drill.sh --machine-jetable [--cible "2026-12-19 14:30:00+00"]
#                          [--echantillon 20] [--sans-garage] [--dry-run]
#   --machine-jetable  confirmation obligatoire : la machine peut être détruite sans conséquence
#   --cible            restauration à un instant donné (UTC) ; sans cible, jusqu'au dernier WAL
#   --echantillon      nombre de factures et de médias contrôlés (20 par défaut)
#   --sans-garage      ne restaure que PostgreSQL
#   --dry-run          affiche le plan et les contrôles du garde-fou, sans lancer de conteneur
#
# Variables, les mêmes que les scripts de sauvegarde (voir docs/exploitation/reprise-apres-sinistre.md) :
#   PGBACKREST_REPO1_* et POSTGRES_USER (docs/exploitation/sauvegardes.md) ;
#   DISTANT_*, SAUVEGARDE_CLE_CHIFFREMENT, SAUVEGARDE_SEL_CHIFFREMENT (docs/exploitation/sauvegarde-garage.md) ;
#   BUTIKI_POSTGRES_IMAGE, BUTIKI_DOCKER_ARGS, BUTIKI_DATABASES, BUTIKI_TABLES_CLES (« schéma.table » séparés
#   par des espaces), BUTIKI_PROD_HOTES (noms d'hôte de production, séparés par des espaces),
#   BUTIKI_RTO_BASE_MAX_S et BUTIKI_RPO_MAX_S (objectifs, 7200 et 900 par défaut).
set -euo pipefail

dossier="$(cd "$(dirname "$0")" && pwd)"
image="${BUTIKI_POSTGRES_IMAGE:-butiki-postgres:16}"
image_garage="butiki/sauvegarde-garage:1"
bases="${BUTIKI_DATABASES:-identity commerce payments notifications}"
tables_cles="${BUTIKI_TABLES_CLES:-identity.accounts shop.shops orders.orders payments.payments}"
rto_max="${BUTIKI_RTO_BASE_MAX_S:-7200}"
rpo_max="${BUTIKI_RPO_MAX_S:-900}"

confirme=0 dry_run=0 sans_garage=0 cible="" echantillon=20
while [ $# -gt 0 ]; do
  case "$1" in
    --machine-jetable) confirme=1; shift ;;
    --dry-run) dry_run=1; shift ;;
    --sans-garage) sans_garage=1; shift ;;
    --cible) cible="${2:?valeur manquante pour --cible}"; shift 2 ;;
    --echantillon) echantillon="${2:?valeur manquante pour --echantillon}"; shift 2 ;;
    *) echo "Option inconnue : $1" >&2; exit 2 ;;
  esac
done
case "$echantillon" in ''|*[!0-9]*) echo "--echantillon attend un entier" >&2; exit 2 ;; esac

log() { printf '%s %s\n' "$(date -u +%FT%TZ)" "$*"; }
echec_garde() { echo "REFUSÉ : $*" >&2; exit 3; }

# --- Garde-fou : ne jamais tourner sur la production -------------------------------------------
[ "$confirme" -eq 1 ] || echec_garde "ajoutez --machine-jetable pour confirmer que cette machine peut être détruite"
# Fichiers d'état laissés par l'installation et le déploiement de production.
for f in /etc/butiki/butiki.env /var/lib/butiki/couleur /var/lib/butiki/deploiements.log; do
  [ ! -e "$f" ] || echec_garde "$f existe : cette machine ressemble à la production"
done
# Nom d'hôte de production déclaré.
for h in ${BUTIKI_PROD_HOTES:-}; do
  [ "$(hostname)" != "$h" ] && [ "$(hostname -f 2>/dev/null || true)" != "$h" ] \
    || echec_garde "le nom d'hôte correspond à la production ($h)"
done
# Conteneurs de production en marche (PostgreSQL, Caddy, Garage, passerelle).
if command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then
  prod="$(docker ps --format '{{.Names}}' | grep -E '^butiki[-_](postgres|caddy|garage|gateway)' || true)"
  [ -z "$prod" ] || echec_garde "des conteneurs de production tournent ici : $(echo "$prod" | tr '\n' ' ')"
elif [ "$dry_run" -eq 0 ]; then
  echo "Docker est requis." >&2; exit 1
fi
log "garde-fou : aucune trace de production"

# --- Plan --------------------------------------------------------------------------------------
suffixe="$(date +%s)-$$"
volume="butiki-exercice-$suffixe"
conteneur="butiki-exercice-$suffixe"
tmp="$(mktemp -d -t butiki-exercice.XXXXXX)"
etapes=("restauration pgBackRest (${cible:-dernier WAL archivé}) dans le volume $volume"
        "démarrage d'un PostgreSQL temporaire sans réseau, attente de la fin du rejeu des WAL"
        "contrôle : flyway_schema_history, lignes des tables clés ($tables_cles)")
[ "$sans_garage" -eq 1 ] || etapes+=("restauration de $echantillon objets (médias) et contrôle de $echantillon factures par empreinte SHA-256")
etapes+=("mesure du RTO et du RPO, nettoyage")
if [ "$dry_run" -eq 1 ]; then
  echo "Essai à blanc : rien n'est lancé."
  for e in "${etapes[@]}"; do echo " - $e"; done
  rmdir "$tmp"
  exit 0
fi

: "${POSTGRES_USER:?POSTGRES_USER est requis}"
erreurs=0
echec() { echo "ECHEC : $*" >&2; erreurs=$((erreurs + 1)); }
sql() { docker exec "$conteneur" psql -X -q -At -U "$POSTGRES_USER" -d "$1" -c "$2"; }
nettoyer() {
  docker rm -f "$conteneur" >/dev/null 2>&1 || true
  docker volume rm "$volume" >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap nettoyer EXIT

debut=$(date +%s)

# --- 1. PostgreSQL -----------------------------------------------------------------------------
# shellcheck source=postgres/reglages.sh
. "$dossier/postgres/reglages.sh"
log "restauration pgBackRest"
args=(--volume "$volume")
[ -z "$cible" ] || args+=(--cible "$cible")
"$dossier/postgres/restaurer.sh" "${args[@]}"
t_restauration=$(date +%s)

env_args=()
for nom in $(compgen -e | grep '^PGBACKREST_' || true); do env_args+=(-e "$nom"); done
# shellcheck disable=SC2086
docker run -d --name "$conteneur" ${BUTIKI_DOCKER_ARGS:-} "${env_args[@]}" -v "$volume:/var/lib/postgresql/data" "$image" \
  postgres -c archive_mode=off -c listen_addresses='' >/dev/null
pret=0
for _ in $(seq 1 180); do
  if docker exec "$conteneur" pg_isready -q -U "$POSTGRES_USER" -d postgres \
     && [ "$(sql postgres 'select pg_is_in_recovery()')" = "f" ]; then pret=1; break; fi
  sleep 2
done
if [ "$pret" -ne 1 ]; then
  docker logs --tail 30 "$conteneur" >&2 || true
  echo "PostgreSQL n'a pas fini la restauration à temps." >&2; exit 1
fi
t_base=$(date +%s)
log "PostgreSQL prêt"

# --- 2. Contrôles de la base -------------------------------------------------------------------
base_factures=""
for base in $bases; do
  echo "== $base"
  if [ "$(sql postgres "select count(*) from pg_database where datname = '$base'")" != "1" ]; then
    echec "base $base absente"; continue
  fi
  schema_flyway="$(sql "$base" "select table_schema from information_schema.tables where table_name = 'flyway_schema_history' limit 1")"
  if [ -z "$schema_flyway" ]; then echec "$base : flyway_schema_history introuvable"; continue; fi
  migrations="$(sql "$base" "select count(*) from \"$schema_flyway\".flyway_schema_history")"
  en_echec="$(sql "$base" "select count(*) from \"$schema_flyway\".flyway_schema_history where success = false")"
  echo "migrations : $migrations (en échec : $en_echec)"
  [ "$migrations" -gt 0 ] || echec "$base : historique Flyway vide"
  [ "$en_echec" -eq 0 ] || echec "$base : migration en échec"
  for t in $tables_cles; do
    if [ "$(sql "$base" "select to_regclass('$t') is not null")" = "t" ]; then
      echo "  $t : $(sql "$base" "select count(*) from $t") lignes"
      touch "$tmp/cle-$t"
    fi
  done
  if [ "$(sql "$base" "select to_regclass('subscriptions.invoices') is not null")" = "t" ]; then base_factures="$base"; fi
done
for t in $tables_cles; do [ -e "$tmp/cle-$t" ] || echec "table clé $t introuvable dans les bases restaurées"; done

# RPO : écart entre le début de l'exercice et la dernière transaction rejouée (valable si la
# production écrit en continu ; sans activité récente, l'écart est plutôt celui de l'activité).
derniere_tx="$(sql postgres "select coalesce(extract(epoch from pg_last_xact_replay_timestamp())::bigint, 0)")"
if [ "$derniere_tx" -gt 0 ]; then rpo=$((debut - derniere_tx)); [ "$rpo" -ge 0 ] || rpo=0; else rpo=-1; fi

# --- 3. Garage ---------------------------------------------------------------------------------
t_garage=$t_base
if [ "$sans_garage" -eq 0 ]; then
  : "${SAUVEGARDE_CLE_CHIFFREMENT:?SAUVEGARDE_CLE_CHIFFREMENT est requis (ou --sans-garage)}" "${SAUVEGARDE_SEL_CHIFFREMENT:?SAUVEGARDE_SEL_CHIFFREMENT est requis}"
  docker image inspect "$image_garage" >/dev/null 2>&1 || docker build -q -t "$image_garage" "$dossier/garage-sauvegarde" >/dev/null
  # Lecture seule : rclone ne voit que le dépôt distant ; l'adresse de Garage est factice (jamais jointe).
  garage_run() {
    docker run --rm --user "$(id -u)" -e HOME=/tmp -e GARAGE_S3_ENDPOINT="${GARAGE_S3_ENDPOINT:-http://invalide.local:1}" \
      -e DISTANT_S3_ENDPOINT -e DISTANT_S3_REGION -e DISTANT_BUCKET -e DISTANT_ACCESS_KEY -e DISTANT_SECRET_KEY -e DISTANT_PROVIDER \
      -e SAUVEGARDE_CLE_CHIFFREMENT -e SAUVEGARDE_SEL_CHIFFREMENT -v "$tmp:/exercice" "$image_garage" "$@"
  }
  # Factures : empreintes lues dans la base restaurée, comparées aux objets déchiffrés du dépôt.
  if [ -n "$base_factures" ]; then
    sql "$base_factures" "select pdf_key || ' ' || pdf_sha256 from subscriptions.invoices where pdf_key is not null order by random() limit $echantillon" >"$tmp/factures.txt"
    if [ -s "$tmp/factures.txt" ]; then
      garage_run env VERIFIER_LISTE=/exercice/factures.txt ./verifier.sh "$echantillon" || echec "factures : écart entre la base et le dépôt"
    else
      echo "aucune facture en base : contrôle ignoré"
    fi
  else
    echo "table subscriptions.invoices absente : contrôle des factures ignoré"
  fi
  # Médias : restauration d'un échantillon dans le dossier temporaire, taille non nulle.
  mkdir -p "$tmp/medias"
  garage_run bash -c "set -euo pipefail; . ./commun.sh
    rclone lsf -R --files-only chiffre:medias | shuf -n $echantillon > /exercice/medias.txt
    [ ! -s /exercice/medias.txt ] || rclone copy --files-from /exercice/medias.txt chiffre:medias /exercice/medias" \
    || echec "médias : restauration de l'échantillon impossible"
  n_medias=0
  while IFS= read -r f; do
    [ -n "$f" ] || continue
    n_medias=$((n_medias + 1))
    [ -s "$tmp/medias/$f" ] || echec "média absent ou vide : $f"
  done <"$tmp/medias.txt" 2>/dev/null || true
  echo "médias restaurés : $n_medias"
  t_garage=$(date +%s)
fi

# --- 4. Bilan ----------------------------------------------------------------------------------
fin=$(date +%s)
rto_base=$((t_base - debut))
echo
echo "=== Bilan de l'exercice ==="
echo "Restauration pgBackRest       : $((t_restauration - debut)) s"
echo "RTO base (prête à servir)     : $rto_base s (objectif $rto_max s)"
[ "$sans_garage" -eq 1 ] || echo "Restauration Garage (échantillon) : $((t_garage - t_base)) s"
echo "Durée totale de l'exercice    : $((fin - debut)) s"
if [ "$rpo" -ge 0 ]; then
  echo "RPO constaté                  : $rpo s (objectif $rpo_max s)"
  [ "$rpo" -le "$rpo_max" ] || echo "Attention : RPO au-dessus de l'objectif (ou simple absence d'activité récente)."
else
  echo "RPO constaté                  : indéterminé (aucune transaction rejouée)"
fi
[ "$rto_base" -le "$rto_max" ] || echec "RTO de la base au-dessus de l'objectif ($rto_base s > $rto_max s)"
if [ "$erreurs" -gt 0 ]; then echo "Exercice en échec ($erreurs erreur(s))." >&2; exit 1; fi
echo "Exercice réussi."
