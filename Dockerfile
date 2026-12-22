# Multi-stage Dockerfile for PrintFlow Backend (Render / Docker production deployment)
FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /build

# Copy parent and module POMs first for better layer caching
COPY pom.xml ./
COPY printflow-backend/pom.xml ./printflow-backend/
COPY printflow-agent/pom.xml ./printflow-agent/

RUN mvn -B -pl printflow-agent,printflow-backend dependency:go-offline

# Copy source and build backend + standalone Print Agent executable JAR
COPY printflow-agent/src ./printflow-agent/src
COPY printflow-backend/src ./printflow-backend/src
RUN mvn -B -pl printflow-agent,printflow-backend package -DskipTests

# Lightweight runtime stage
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Non-root user for security
RUN addgroup -S printflow && adduser -S printflow -G printflow \
    && mkdir -p /app/storage/private \
    && chown -R printflow:printflow /app

COPY --from=builder --chown=printflow:printflow /build/printflow-backend/target/printflow-backend-0.1.0-SNAPSHOT.jar app.jar
COPY --from=builder --chown=printflow:printflow /build/printflow-agent/target/printflow-agent-0.1.0-SNAPSHOT.jar /app/printflow-agent.jar

USER printflow

ENV PORT=8080 \
    SPRING_PROFILES_ACTIVE=prod \
    PRINTFLOW_STORAGE_DIR=/app/storage/private \
    PRINTFLOW_AGENT_JAR_PATH=/app/printflow-agent.jar \
    JAVA_OPTS="-XX:MaxRAMPercentage=65.0 -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD wget -qO- "http://localhost:${PORT}/api/v1/health" || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${PORT} -jar /app/app.jar"]
