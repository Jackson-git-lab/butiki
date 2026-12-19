# PostgreSQL de production avec pgBackRest (sauvegardes et archivage des journaux WAL).
FROM postgres:16-alpine

RUN apk add --no-cache pgbackrest tzdata \
    && mkdir -p /var/spool/pgbackrest /var/log/pgbackrest /etc/pgbackrest \
    && chown postgres:postgres /var/spool/pgbackrest /var/log/pgbackrest

COPY pgbackrest.conf /etc/pgbackrest/pgbackrest.conf
