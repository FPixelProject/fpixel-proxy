# Multi-architecture Velocity + Geyser + Floodgate + fpixel-bridge Dockerfile (linux/arm64 + linux/amd64)
FROM eclipse-temurin:21-jdk-jammy AS builder

WORKDIR /workspace
COPY fpixel-bridge-plugin/ ./

RUN chmod +x ./gradlew && ./gradlew jar --no-daemon

FROM eclipse-temurin:25-jre AS runtime

RUN apt-get update && apt-get install -y --no-install-recommends \
      ca-certificates \
      curl \
      gettext-base \
      jq \
    && rm -rf /var/lib/apt/lists/*

RUN useradd --system --create-home --home-dir /server --shell /usr/sbin/nologin velocity
WORKDIR /server

# Download latest Velocity 4.4.0 (MC 26.3+ compatible) build from PaperMC Fill v3 API
ARG VELOCITY_VERSION=4.4.0
RUN set -eux; \
    VELOCITY_URL="$(curl -fsSL "https://fill.papermc.io/v3/projects/velocity/versions/${VELOCITY_VERSION}/builds" | jq -r '.[0].downloads["server:default"].url')"; \
    test -n "${VELOCITY_URL}" && test "${VELOCITY_URL}" != "null"; \
    curl -fsSL "${VELOCITY_URL}" -o /server/velocity.jar

# Download Geyser-Velocity, Floodgate-Velocity, and authlib-injector (Yggdrasil session verification)
ARG AUTHLIB_INJECTOR_VERSION=1.2.8
RUN mkdir -p /server/plugins /server/templates /server/data && \
    curl -fsSL "https://download.geysermc.org/v2/projects/geyser/versions/latest/builds/latest/downloads/velocity" -o /server/plugins/Geyser-Velocity.jar && \
    curl -fsSL "https://download.geysermc.org/v2/projects/floodgate/versions/latest/builds/latest/downloads/velocity" -o /server/plugins/floodgate-velocity.jar && \
    curl -fsSL "https://github.com/yushijinhun/authlib-injector/releases/download/v${AUTHLIB_INJECTOR_VERSION}/authlib-injector-${AUTHLIB_INJECTOR_VERSION}.jar" -o /server/authlib-injector.jar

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
