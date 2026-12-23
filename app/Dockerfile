# syntax=docker/dockerfile:1

# ==============================================================================
# Multi-stage Dockerfile for Module 07 PoC (non-root runtime container)
# NOTE: Before production/enterprise use, pin both base images by @sha256:...
#       digest (never rely on mutable tags alone), e.g.:
#       docker buildx imagetools inspect eclipse-temurin:21-jre-alpine
# ==============================================================================

FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace

# Install Maven without baking extra tools into the final runtime image
RUN apk add --no-cache maven

COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Create a dedicated non-root user/group (per AGENTS.md least-privilege rule)
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build --chown=appuser:appgroup /workspace/target/supplychain-demo-*.jar /app/app.jar

USER appuser
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
