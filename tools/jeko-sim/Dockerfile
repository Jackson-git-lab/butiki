FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
# Tests et format sont vérifiés par la CI.
RUN mvn -B -ntp -q package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -H sim
COPY --from=build /app/target/jeko-sim-*.jar /app.jar
USER sim
EXPOSE 8090
ENTRYPOINT ["java", "-jar", "/app.jar"]
