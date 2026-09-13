# ============================================================
# Athena — Multi-stage Dockerfile for Spring Boot backend
# ============================================================
#
# Stage 1 (builder): Compile and package with Maven
# Stage 2 (runtime): Minimal JRE image — no build tools
# ============================================================

# ── Stage 1: Build ───────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-17-alpine AS builder

WORKDIR /workspace

# Copy pom.xml first to cache dependency layer
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source and build
COPY src ./src
RUN mvn package -B -DskipTests

# ── Stage 2: Runtime ─────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine AS runtime

# Non-root user for security
RUN addgroup -S athena && adduser -S athena -G athena
USER athena

WORKDIR /app

# Copy the fat JAR from builder
COPY --from=builder /workspace/target/*.jar app.jar

# JVM tuning for containers
ENV JAVA_OPTS="\
  -XX:+UseContainerSupport \
  -XX:MaxRAMPercentage=75.0 \
  -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
