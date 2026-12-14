# Multi-architecture Velocity + Geyser + Floodgate + fpixel-bridge Dockerfile (linux/arm64 + linux/amd64)
FROM eclipse-temurin:21-jdk-jammy AS builder

WORKDIR /workspace
COPY fpixel-bridge-plugin/ ./

RUN chmod +x ./gradlew && ./gradlew jar --no-daemon

FROM eclipse-temurin:21-jre-jammy AS runtime

RUN apt-get update && apt-get install -y --no-install-recommends \
      ca-certificates \
      curl \
      gettext-base \
      jq \
    && rm -rf /var/lib/apt/lists/*

RUN useradd --system --create-home --home-dir /server --shell /usr/sbin/nologin velocity
WORKDIR /server

# Download latest Velocity 3.4.0-SNAPSHOT build from PaperMC Fill API
RUN set -eux; \
    VELOCITY_BUILD="$(curl -fsSL https://api.papermc.io/v2/projects/velocity/versions/3.4.0-SNAPSHOT | jq -r '.builds[-1]')"; \
    VELOCITY_JAR="velocity-3.4.0-SNAPSHOT-${VELOCITY_BUILD}.jar"; \
    curl -fsSL "https://api.papermc.io/v2/projects/velocity/versions/3.4.0-SNAPSHOT/builds/${VELOCITY_BUILD}/downloads/${VELOCITY_JAR}" -o /server/velocity.jar

# Download Geyser-Velocity and Floodgate-Velocity
RUN mkdir -p /server/plugins /server/templates /server/data && \
    curl -fsSL "https://download.geysermc.org/v2/projects/geyser/versions/latest/builds/latest/downloads/velocity" -o /server/plugins/Geyser-Velocity.jar && \
    curl -fsSL "https://download.geysermc.org/v2/projects/floodgate/versions/latest/builds/latest/downloads/velocity" -o /server/plugins/floodgate-velocity.jar

# Copy compiled fpixel-bridge-plugin
COPY --from=builder /workspace/build/libs/fpixel-bridge-plugin-0.1.0.jar /server/plugins/fpixel-bridge-plugin.jar

# Copy configuration templates and entrypoint
COPY config/velocity/velocity.toml.template /server/templates/velocity.toml.template
COPY config/fpixel-bridge/config.toml.template /server/templates/fpixel-bridge.toml.template
COPY config/geyser/config.yml /server/templates/geyser-config.yml
COPY config/floodgate/config.yml /server/templates/floodgate-config.yml
COPY docker/entrypoint.sh /server/entrypoint.sh

RUN chmod +x /server/entrypoint.sh && chown -R velocity:velocity /server

USER velocity

EXPOSE 25565/tcp 19132/udp

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${VELOCITY_PORT:-25565}"]

ENTRYPOINT ["/server/entrypoint.sh"]
