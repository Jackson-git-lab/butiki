# syntax=docker/dockerfile:1
# Image de la vitrine : serveur Next.js autonome (mode standalone).

FROM node:22-alpine AS build
ENV COREPACK_ENABLE_DOWNLOAD_PROMPT=0 NEXT_TELEMETRY_DISABLED=1
WORKDIR /repo
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
RUN corepack enable && pnpm fetch
COPY . .
# Inscrit dans le code à la construction. API_URL et VITRINE_REVALIDATE_TOKEN sont lus au démarrage.
ARG NEXT_PUBLIC_ROOT_DOMAIN=butiki.ci
RUN pnpm install --offline --frozen-lockfile --filter "@butiki/vitrine..." \
    && NEXT_OUTPUT=standalone pnpm --filter @butiki/vitrine build \
    && mkdir -p apps/vitrine/public

FROM node:22-alpine
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 HOSTNAME=0.0.0.0 PORT=3000
# Le serveur n'a besoin que de node : sans npm ni yarn, moins de code exposé.
RUN rm -rf /usr/local/lib/node_modules /usr/local/bin/npm /usr/local/bin/npx /usr/local/bin/corepack \
    /usr/local/bin/yarn /usr/local/bin/yarnpkg /opt/yarn*
WORKDIR /app
COPY --from=build /repo/apps/vitrine/.next/standalone ./
COPY --from=build /repo/apps/vitrine/.next/static ./apps/vitrine/.next/static
COPY --from=build /repo/apps/vitrine/public ./apps/vitrine/public
# Les pages régénérées (ISR) sont réécrites sur le disque : le serveur ne peut modifier que ces deux dossiers.
RUN mkdir -p apps/vitrine/.next/cache && chown -R 10001:10001 apps/vitrine/.next/cache apps/vitrine/.next/server
USER 10001:10001
EXPOSE 3000
CMD ["node", "apps/vitrine/server.js"]
