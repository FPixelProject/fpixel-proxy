#!/usr/bin/env bash
set -euo pipefail

export VELOCITY_PORT="${VELOCITY_PORT:-25565}"
export VELOCITY_ONLINE_MODE="${VELOCITY_ONLINE_MODE:-false}"
export PAPER_V2_HOST="${PAPER_V2_HOST:-host.docker.internal}"
export PAPER_V2_PORT="${PAPER_V2_PORT:-25566}"
export QUARANTINE_HOST="${QUARANTINE_HOST:-host.docker.internal}"
export QUARANTINE_PORT="${QUARANTINE_PORT:-25567}"
export QUARANTINE_SERVER="${QUARANTINE_SERVER:-quarantine}"
export TARGET_SERVER="${TARGET_SERVER:-v2-paper}"
export FPIXEL_API_URL="${FPIXEL_API_URL:-http://fpixel-platform-core:3000}"
export INTERNAL_V2_API_KEY="${INTERNAL_V2_API_KEY:-}"
export FPIXEL_PROXY_MODE="${FPIXEL_PROXY_MODE:-v2}"
export PROXY_CONTROL_PORT="${PROXY_CONTROL_PORT:-25580}"
export JAVA_MIN_MEM="${JAVA_MIN_MEM:-256M}"
export JAVA_MAX_MEM="${JAVA_MAX_MEM:-512M}"

mkdir -p /server/data /server/plugins/Geyser-Velocity /server/plugins/floodgate /server/plugins/fpixel-bridge

# Render Velocity and FPixel Bridge configs from templates
envsubst '${VELOCITY_PORT} ${VELOCITY_ONLINE_MODE} ${PAPER_V2_HOST} ${PAPER_V2_PORT} ${QUARANTINE_HOST} ${QUARANTINE_PORT} ${QUARANTINE_SERVER} ${TARGET_SERVER}' \
  < /server/templates/velocity.toml.template \
  > /server/velocity.toml

# In v3 mode, never register or fall back to legacy v2-paper / quarantine servers
if [ "${FPIXEL_PROXY_MODE}" = "v3" ]; then
  awk '
    /^\[servers\]$/ {
      print "[servers]"
      print "try = []"
      skip = 1
      next
    }
    skip && /^\[/ {
      skip = 0
    }
    !skip { print }
  ' /server/velocity.toml > /server/velocity.toml.tmp && mv /server/velocity.toml.tmp /server/velocity.toml
fi

envsubst '${FPIXEL_API_URL} ${INTERNAL_V2_API_KEY} ${QUARANTINE_SERVER} ${TARGET_SERVER} ${FPIXEL_PROXY_MODE} ${PROXY_CONTROL_PORT}' \
  < /server/templates/fpixel-bridge.toml.template \
  > /server/plugins/fpixel-bridge/config.toml

# Seed Geyser & Floodgate configs if missing
if [ ! -f /server/plugins/Geyser-Velocity/config.yml ]; then
  cp /server/templates/geyser-config.yml /server/plugins/Geyser-Velocity/config.yml
fi

if [ ! -f /server/plugins/floodgate/config.yml ]; then
  cp /server/templates/floodgate-config.yml /server/plugins/floodgate/config.yml
fi

# Persist Floodgate key.pem in /server/data so it survives container recreates and can be copied to Paper 26.3
if [ -f /server/data/floodgate-key.pem ]; then
  ln -sf /server/data/floodgate-key.pem /server/plugins/floodgate/key.pem
elif [ -f /server/plugins/floodgate/key.pem ]; then
  cp /server/plugins/floodgate/key.pem /server/data/floodgate-key.pem
  ln -sf /server/data/floodgate-key.pem /server/plugins/floodgate/key.pem
fi

# Render Velocity modern forwarding secret
if [ -n "${VELOCITY_FORWARDING_SECRET:-}" ]; then
  printf '%s' "${VELOCITY_FORWARDING_SECRET}" > /server/forwarding.secret
elif [ -f /server/data/forwarding.secret ]; then
  cp /server/data/forwarding.secret /server/forwarding.secret
else
  head -c 24 /dev/urandom | base64 | tr -d '\n' > /server/data/forwarding.secret
  cp /server/data/forwarding.secret /server/forwarding.secret
fi
chmod 600 /server/forwarding.secret

# Keep Geyser's Floodgate key symlinked if generated after first boot
ln -sf /server/plugins/floodgate/key.pem /server/plugins/Geyser-Velocity/key.pem

EXTRA_JVM_ARGS=()
if [ "${VELOCITY_ONLINE_MODE}" = "true" ] && [ -n "${FPIXEL_API_URL}" ] && [ -f /server/authlib-injector.jar ]; then
  EXTRA_JVM_ARGS+=("-javaagent:/server/authlib-injector.jar=${FPIXEL_API_URL}")
fi

exec java \
  "${EXTRA_JVM_ARGS[@]}" \
  -Xms"${JAVA_MIN_MEM}" \
  -Xmx"${JAVA_MAX_MEM}" \
  -XX:+UseG1GC \
  -XX:G1HeapRegionSize=4M \
  -XX:+UnlockExperimentalVMOptions \
  -XX:+ParallelRefProcEnabled \
  -XX:+AlwaysPreTouch \
  -jar /server/velocity.jar
