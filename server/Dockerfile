# Runtime image for the Ktor server.
#
# The JAR is built by Gradle outside Docker, so the image stays small and the
# arm64 build doesn't run Gradle under emulation:
#   ./gradlew :server:buildFatJar
#   docker build -t recipe-catalog-server server
#
# Config comes only from environment variables (DATABASE_URL, DATABASE_USER,
# DATABASE_PASSWORD, PORT, LOG_LEVEL, CLIENT_IP_HEADER, IMAGES_DIR); recipes live in
# PostgreSQL, and photos in the folder mounted at IMAGES_DIR, so the same image runs on the NAS and on
# Cloud Run.

FROM eclipse-temurin:21-jre-noble

# Run as an unprivileged user with a fixed id.
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --no-create-home --shell /usr/sbin/nologin app

WORKDIR /app
COPY --chown=app:app build/libs/server-all.jar app.jar

USER 10001:10001

ENV PORT=8080 \
    LOG_LEVEL=INFO \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080

# Lets Docker (and Synology Container Manager) show whether the server is up.
# Cloud Run ignores this and uses its own probes.
HEALTHCHECK --interval=30s --timeout=3s --start-period=20s --retries=3 \
  CMD curl -fsS "http://localhost:${PORT}/health" > /dev/null || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
