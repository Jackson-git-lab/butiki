# syntax=docker/dockerfile:1
# Bibliothèques Maven déjà téléchargées (cache de la CI), voir infra/dev/compose.ci.yaml. Vide par défaut.
FROM scratch AS m2

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
# Tests et format sont vérifiés par la CI.
# Maven Central limite parfois le débit (429) : deux nouvelles tentatives, plus espacées.
RUN --mount=type=bind,from=m2,target=/m2 \
    build() { mvn -B -ntp -q -U -Dmaven.repo.local.tail=/m2 package -DskipTests; } \
    && { build || { sleep 60 && build; } || { sleep 180 && build; }; }

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -H sim
COPY --from=build /app/target/jeko-sim-*.jar /app.jar
USER sim
EXPOSE 8090
ENTRYPOINT ["java", "-jar", "/app.jar"]
