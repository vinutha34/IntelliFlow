# ---- Build stage: compile with Maven ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q -DskipTests package

# ---- Run stage: small JRE image ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/intelliflow-backend-1.0.0.jar app.jar
# Railway/Render inject PORT; application.yml reads it (default 8080).
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
