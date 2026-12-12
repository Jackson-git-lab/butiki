# syntax=docker/dockerfile:1
# Image de fichiers statiques servis par Caddy. APP : backoffice, admin (Vite) ou landing (export Next.js).

FROM node:22-alpine AS build
ENV COREPACK_ENABLE_DOWNLOAD_PROMPT=0 NEXT_TELEMETRY_DISABLED=1
WORKDIR /repo
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
# Les dépendances ne sont retéléchargées que si le fichier de verrouillage change.
RUN corepack enable && pnpm fetch
COPY . .
ARG APP
# Dossier produit par la construction : dist pour Vite, out pour Next.js.
ARG OUTPUT=dist
# Adresses inscrites dans les fichiers à la construction : VITE_SITE_URL pour le back-office et
# l'administration, NEXT_PUBLIC_* pour le site public (valeurs de production par défaut dans le code).
ARG VITE_SITE_URL=https://butiki.ci
ARG NEXT_PUBLIC_SITE_URL
ARG NEXT_PUBLIC_APP_URL
RUN pnpm install --offline --frozen-lockfile --filter "@butiki/${APP:?}..." \
    && pnpm --filter "@butiki/${APP}" build \
    && mv "apps/${APP}/${OUTPUT}" /site

FROM caddy:2.11-alpine
# spa : toute adresse inconnue revient à index.html ; pages : une page par dossier, 404 sinon.
ARG ROUTES=spa
ENV CADDY_ROUTES=$ROUTES
# Le port 8080 ne demande aucun privilège : on retire celui que porte le binaire.
RUN setcap -r /usr/bin/caddy
COPY infra/docker/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /site /srv
# Caddy n'a rien à conserver : ce qu'il écrit malgré tout va dans /tmp.
ENV XDG_CONFIG_HOME=/tmp XDG_DATA_HOME=/tmp
USER 10001:10001
EXPOSE 8080
