#!/usr/bin/env bash
# Ce que Caddy refuse ou transmet en production : le Caddyfile réel, devant un faux amont, avec des
# certificats locaux. Demande docker.
#
#   tests/deploiement/caddy.sh
set -euo pipefail

racine=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
tmp=$(mktemp -d)
nom=butiki-essai-caddy-$$
trap 'docker rm -f "$nom" >/dev/null 2>&1; rm -rf "$tmp"' EXIT
chmod 755 "$tmp"

mkdir "$tmp/actif"
for service in gateway backoffice admin landing vitrine; do
  echo "reverse_proxy 127.0.0.1:3902" >"$tmp/actif/$service.caddy"
done
# Faux Commerce : seule la boutique « chez-awa » existe.
echo "reverse_proxy 127.0.0.1:3903" >"$tmp/actif/commerce.caddy"
sed -e '0,/^{$/s//{\n\tlocal_certs\n\tskip_install_trust/' -e 's/^\t\ton_demand$/\t\ton_demand\n\t\tissuer internal/' \
  "$racine/infra/prod/deploiement/Caddyfile" >"$tmp/Caddyfile"
printf '\nhttp://:3902 {\n\trespond "amont {http.request.body}" 200\n}\n' >>"$tmp/Caddyfile"
cat >>"$tmp/Caddyfile" <<'CADDY'
http://:3903 {
	@connue query domain=chez-awa.butiki.test
	respond @connue 200
	respond 404
}
# Fausse API S3 : rend le corps reçu et les en-têtes qui ne doivent pas lui parvenir.
http://:3900 {
	# Le corps est lu en entier, comme le ferait Garage : la limite de taille s'applique à la lecture.
	respond "s3 [{header.Authorization}{header.X-Amz-Copy-Source}] {http.request.body}" 200
}
CADDY

hotes=()
for hote in butiki.test api.butiki.test pro.butiki.test admin.butiki.test media.butiki.test chez-awa.butiki.test inconnue.butiki.test a.chez-awa.butiki.test garage; do
  hotes+=(--add-host "$hote:127.0.0.1")
done
docker run -d --name "$nom" "${hotes[@]}" \
  -e ROOT_DOMAIN=butiki.test -e ACME_EMAIL=essai@butiki.test -e ADMIN_ALLOWED_IPS=127.0.0.1/32 \
  -v "$tmp/Caddyfile:/etc/caddy/Caddyfile:ro" -v "$tmp/actif:/etc/caddy/actif:ro" \
  -v "$racine/infra/prod/securite/caddy-journaux.caddyfile:/etc/caddy/caddy-journaux.caddyfile:ro" \
  caddy:2.11-alpine >/dev/null

code() {
  docker exec "$nom" wget -S -q -O /dev/null --no-check-certificate "$1" 2>&1 |
    awk '$1 ~ /^HTTP\// { c = $2 } END { print c }' || true
}

for _ in $(seq 30); do
  [[ $(code https://chez-awa.butiki.test/) == 200 ]] && break
  sleep 1
done

echecs=0
attendre() {
  local obtenu
  obtenu=$(code "https://$2")
  if [[ $obtenu == "$1" ]]; then
    echo "ok : $1 $2"
  else
    echo "échec : $2 répond ${obtenu:-rien}, attendu $1" >&2
    echecs=$((echecs + 1))
  fi
}

# Métriques et sondes
for chemin in actuator actuator/prometheus actuator/health/liveness; do
  attendre 404 "api.butiki.test/$chemin"
  attendre 404 "pro.butiki.test/$chemin"
  attendre 404 "pro.butiki.test/api/$chemin"
  attendre 404 "admin.butiki.test/$chemin"
  attendre 404 "admin.butiki.test/api/$chemin"
done
attendre 404 api.butiki.test//actuator/prometheus
attendre 404 api.butiki.test/%61ctuator/prometheus

# Photos d'origine
attendre 404 media.butiki.test/boutiques/1/photo/original
attendre 404 media.butiki.test/boutiques/1/photo/ORIGINAL
attendre 200 media.butiki.test/boutiques/1/photo/800.webp

# Taille des envois : au-delà de la limite, refus ; en dessous, le CSV d'import passe.
envoyer() {
  docker exec "$nom" sh -c "head -c $1 /dev/zero >/tmp/corps && wget -S -q -O /dev/null --no-check-certificate \
    --post-file=/tmp/corps https://api.butiki.test/shops 2>&1" | awk '$1 ~ /^HTTP\// { c = $2 } END { print c }' || true
}
for essai in "3200000 200" "5000000 413"; do
  read -r taille attendu <<<"$essai"
  obtenu=$(envoyer "$taille")
  if [[ $obtenu == "$attendu" ]]; then
    echo "ok : $attendu envoi de $taille octets"
  else
    echo "échec : envoi de $taille octets répond ${obtenu:-rien}, attendu $attendu" >&2
    echecs=$((echecs + 1))
  fi
done

# Régénération des vitrines
attendre 404 chez-awa.butiki.test/api/revalidate
attendre 404 chez-awa.butiki.test/api/revalidate/

# Aucun certificat, donc aucune réponse, pour un nom que Commerce refuse
for hote in inconnue.butiki.test a.chez-awa.butiki.test; do
  obtenu=$(code "https://$hote/")
  if [[ -z $obtenu ]]; then
    echo "ok : pas de certificat pour $hote"
  else
    echo "échec : $hote répond $obtenu, aucun certificat attendu" >&2
    echecs=$((echecs + 1))
  fi
done

# Le reste passe
attendre 200 butiki.test/
attendre 200 api.butiki.test/.well-known/jwks.json
attendre 200 pro.butiki.test/
attendre 200 pro.butiki.test/api/auth/refresh
attendre 200 admin.butiki.test/
attendre 200 admin.butiki.test/api/admin/shops
attendre 200 chez-awa.butiki.test/
attendre 404 pro.butiki.test/api/admin/shops

# En-têtes des pages : cadre refusé tout de suite, politique complète seulement signalée.
entete() {
  local hote=$1 attendu=$2
  if docker exec "$nom" wget -S -q -O /dev/null --no-check-certificate "https://$hote/" 2>&1 |
    tr -d '\r' | grep -i -- "$attendu" >/dev/null; then
    echo "ok : $hote envoie $attendu"
  else
    echo "échec : $hote n'envoie pas $attendu" >&2
    echecs=$((echecs + 1))
  fi
}
for hote in butiki.test pro.butiki.test admin.butiki.test chez-awa.butiki.test; do
  entete "$hote" "Content-Security-Policy: frame-ancestors 'none'"
  entete "$hote" "X-Frame-Options: DENY"
  entete "$hote" "Content-Security-Policy-Report-Only: default-src 'self';"
done
entete pro.butiki.test "connect-src 'self' https://media.butiki.test;"

# Administration fermée aux adresses hors liste : la demande part d'un autre conteneur.
adresse=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$nom")
for chemin in "" api/auth/refresh api/actuator; do
  obtenu=$(docker run --rm --add-host "admin.butiki.test:$adresse" caddy:2.11-alpine \
    wget -S -q -O /dev/null --no-check-certificate "https://admin.butiki.test/$chemin" 2>&1 |
    awk '$1 ~ /^HTTP\// { c = $2 } END { print c }' || true)
  if [[ $obtenu == 403 ]]; then
    echo "ok : 403 admin.butiki.test/$chemin hors liste"
  else
    echo "échec : admin.butiki.test/$chemin hors liste répond ${obtenu:-rien}, attendu 403" >&2
    echecs=$((echecs + 1))
  fi
done

# Envoi des images : seul le dépôt d'un original par URL signée atteint l'API S3, et il n'est ouvert qu'au back-office.
depot=butiki-media/shops/1/media/2/original
signature='X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=abc'
demander() { # méthode, URL, taille du corps, en-têtes ajoutés... : code, en-têtes et corps de la réponse
  docker run --rm --network "container:$nom" curlimages/curl:8.16.0 sh -c '
    methode=$1 url=$2 taille=$3
    shift 3
    for entete; do set -- "$@" -H "$entete"; shift; done
    head -c "$taille" /dev/zero | curl -sk -i --http1.1 --resolve media.butiki.test:443:127.0.0.1 -H "Expect:" \
      -X "$methode" "$@" --data-binary @- "$url"' sh "$@" || true
}
verifier() { # libellé, motif attendu dans la réponse, demande...
  local libelle=$1 motif=$2 reponse
  shift 2
  reponse=$(demander "$@")
  if grep -qiE "$motif" <<<"$reponse"; then
    echo "ok : $libelle"
  else
    echo "échec : $libelle (réponse : $(head -1 <<<"$reponse"))" >&2
    echecs=$((echecs + 1))
  fi
}
url="https://media.butiki.test/$depot?$signature"
verifier "image de 10 Mio transmise" '^HTTP/[0-9.]+ 200' PUT "$url" 10485760
verifier "au-delà de 10 Mio refusé" '^HTTP/[0-9.]+ 413' PUT "$url" 10485761
verifier "réponse lisible par le back-office" '^access-control-allow-origin: https://pro\.butiki\.test.?$' PUT "$url" 10
verifier "en-têtes S3 ajoutés par le client retirés" '^s3 \[\]' PUT "$url" 10 \
  "Authorization: AWS4-HMAC-SHA256 essai" "X-Amz-Copy-Source: /butiki-media/autre"
verifier "demande CORS préalable" '^access-control-allow-origin: https://pro\.butiki\.test.?$' OPTIONS "$url" 0
# Tout le reste va au site web de Garage (faux amont « amont ») ou est refusé, jamais à l'API S3.
for essai in "PUT $depot" "GET $depot?$signature" "DELETE $depot?$signature" "POST $depot?$signature" \
  "PUT butiki-media/shops/1/media/2/v1/800.webp?$signature" "PUT butiki-invoices/shops/1/media/2/original?$signature" \
  "GET butiki-media?list-type=2"; do
  read -r methode chemin <<<"$essai"
  reponse=$(demander "$methode" "https://media.butiki.test/$chemin" 0)
  if [[ -n $reponse ]] && ! grep -q '^s3 ' <<<"$reponse"; then
    echo "ok : $methode $chemin n'atteint pas l'API S3"
  else
    echo "échec : $methode $chemin atteint l'API S3 ou reste sans réponse" >&2
    echecs=$((echecs + 1))
  fi
done

if ((echecs)); then
  docker logs "$nom" 2>&1 | tail -20 >&2
  exit 1
fi
