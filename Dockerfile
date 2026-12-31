FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY intelliflow-backend/pom.xml .
RUN mvn -q dependency:go-offline
COPY intelliflow-backend/src ./src
RUN mvn -q -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/intelliflow-backend-1.0.0.jar app.jar
ENV SPRING_PROFILES_ACTIVE=h2 CORS_ALLOWED_ORIGINS=* JAVA_TOOL_OPTIONS="-Xmx160m -Xms64m"
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
