FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# Tests need a database; run them locally before deploying.
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system app
USER app
COPY --from=build /app/target/krikbuzz-live-1.0.0.jar /app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app.jar"]
