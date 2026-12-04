# syntax=docker/dockerfile:1

# --- budowanie ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src ./src
# Testy uruchamia się osobno (mvn test / docker compose run) - obraz budujemy szybko.
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests

# --- uruchomienie ---
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 app
COPY --from=build /app/target/app.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
