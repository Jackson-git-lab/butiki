#!/bin/sh
# Crée une base et un utilisateur propriétaire par service, au premier démarrage du conteneur.
set -eu

for db in $BUTIKI_DATABASES; do
  echo "Création de la base et de l'utilisateur « $db »"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v db="$db" -v pwd="$BUTIKI_DB_PASSWORD" <<'SQL'
CREATE ROLE :"db" LOGIN PASSWORD :'pwd';
CREATE DATABASE :"db" OWNER :"db";
REVOKE ALL ON DATABASE :"db" FROM PUBLIC;
SQL
done
