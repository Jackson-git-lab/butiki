# syntax=docker/dockerfile:1
# Image d'un service Spring Boot. MODULE : dossier Maven dans services/ (gateway, identity, commerce/app…).

# Bibliothèques Maven déjà téléchargées sur la machine (cache de la CI), fournies par build.sh avec
# « --build-context m2=… ». Vide par défaut : tout vient alors de Maven Central.
FROM scratch AS m2

FROM maven:3.10.2-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /build
COPY services/ ./
# Liste des produits interdits, reprise dans le catalogue (ressource Maven « ../../../contracts »).
COPY contracts/prohibited-products.json /contracts/
# Les tests tournent dans la CI, pas pendant la construction de l'image.
# Maven Central limite parfois le débit (429) : deux nouvelles tentatives, plus espacées.
RUN --mount=type=cache,target=/root/.m2 \
    --mount=type=bind,from=m2,target=/m2 \
    build() { mvn -B -ntp -q -U -Dmaven.repo.local.tail=/m2 -pl "${MODULE:?}" -am -Dmaven.test.skip=true package; } \
    && { build || { sleep 60 && build; } || { sleep 180 && build; }; } \
    && cp "$MODULE"/target/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination layers

FROM eclipse-temurin:21-jre-noble
WORKDIR /app
# Une couche par fréquence de changement : un nouveau code ne renvoie pas les bibliothèques.
COPY --from=build /build/layers/dependencies/ ./
COPY --from=build /build/layers/spring-boot-loader/ ./
COPY --from=build /build/layers/snapshot-dependencies/ ./
COPY --from=build /build/layers/application/ ./
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
USER 10001:10001
ENTRYPOINT ["java", "-jar", "application.jar"]
