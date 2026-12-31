#!/bin/sh
# Crée une base par service, au premier démarrage du conteneur.
# En développement : un utilisateur propriétaire « <base> », mot de passe BUTIKI_DB_PASSWORD.
# En production (BUTIKI_DB_PASSWORD_<BASE> fourni) : « <base> » possède la base sans pouvoir se connecter,
# le service se connecte avec « <base>_app » et son propre mot de passe (comme infra/prod/deploiement/comptes-base.sh).
set -eu

for db in $BUTIKI_DATABASES; do
  eval "mdp=\${BUTIKI_DB_PASSWORD_$(echo "$db" | tr '[:lower:]' '[:upper:]'):-}"
  if [ -n "$mdp" ]; then
    echo "Création de la base « $db » et de l'utilisateur « ${db}_app »"
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
      -v db="$db" -v app="${db}_app" -v pwd="$mdp" <<'SQL'
CREATE ROLE :"db" NOLOGIN;
CREATE DATABASE :"db" OWNER :"db";
REVOKE ALL ON DATABASE :"db" FROM PUBLIC;
CREATE ROLE :"app" LOGIN PASSWORD :'pwd' IN ROLE :"db";
ALTER ROLE :"app" SET role = :'db';
SQL
  else
    echo "Création de la base et de l'utilisateur « $db »"
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
      -v db="$db" -v pwd="$BUTIKI_DB_PASSWORD" <<'SQL'
CREATE ROLE :"db" LOGIN PASSWORD :'pwd';
CREATE DATABASE :"db" OWNER :"db";
REVOKE ALL ON DATABASE :"db" FROM PUBLIC;
SQL
  fi
done
