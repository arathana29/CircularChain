# ---- Build stage ---------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Copy the POM first so dependency downloads stay cached between builds.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---- Runtime stage -------------------------------------------------------
FROM eclipse-temurin:21-jre AS runtime

# curl is used only by the container healthcheck.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# A dedicated unprivileged user. The container never runs as root.
RUN groupadd --system --gid 1001 circularchain \
    && useradd --system --uid 1001 --gid circularchain --home /app --shell /usr/sbin/nologin circularchain

WORKDIR /app

# Uploaded photos live here; mount a volume so they survive container restarts.
RUN mkdir -p /app/uploads && chown -R circularchain:circularchain /app
VOLUME ["/app/uploads"]

COPY --from=build --chown=circularchain:circularchain \
    /workspace/target/circularchain-backend-1.0.0.jar /app/app.jar

USER circularchain

EXPOSE 8080

# The app answers /api/health only when the database is reachable.
HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=5 \
    CMD curl -fsS http://127.0.0.1:8080/api/health | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+UseContainerSupport", "-jar", "/app/app.jar"]
