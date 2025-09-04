# --- Build stage uses Maven image; no mvnw needed ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# copy pom first to leverage layer caching
COPY pom.xml ./
RUN mv -f /usr/share/maven/ref/settings-docker.xml /usr/share/maven/ref/settings-docker.xml || true

# pre-fetch deps (will no-op without settings file)
RUN mvn -q -B -DskipTests dependency:go-offline

# now copy sources
COPY src ./src

# build
RUN mvn -q -B -DskipTests package

# --- Runtime stage ---
FROM eclipse-temurin:21-jre
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC"
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --retries=3 CMD curl -f http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
