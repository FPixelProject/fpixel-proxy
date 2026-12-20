package net.fpixel.bridge.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads flat TOML configuration for fpixel-bridge and applies environment overrides.
 */
public record BridgeConfig(
    String apiBaseUrl,
    String internalV2ApiKey,
    String quarantineServer,
    String targetServer,
    String proxyMode,
    int proxyControlPort,
    int requestTimeoutMs
) {
  public static BridgeConfig load(Path dataDirectory) throws IOException {
    Files.createDirectories(dataDirectory);
    Path configFile = dataDirectory.resolve("config.toml");

    Map<String, String> values = new HashMap<>();
    if (Files.exists(configFile)) {
      for (String rawLine : Files.readAllLines(configFile, StandardCharsets.UTF_8)) {
        String line = stripComments(rawLine).trim();
        if (line.isEmpty() || line.startsWith("[")) {
          continue;
        }
        int eq = line.indexOf('=');
        if (eq <= 0) {
          continue;
        }
        String key = line.substring(0, eq).trim();
        String val = unquote(line.substring(eq + 1).trim());
        values.put(key, val);
      }
    }

    String apiBaseUrl = envOrMap("FPIXEL_API_URL", values.get("api_base_url"), "http://fpixel-platform-core:3000");
    String internalKey = envOrMap("INTERNAL_V2_API_KEY", values.get("internal_v2_api_key"), "");
    String quarantine = envOrMap("QUARANTINE_SERVER", values.get("quarantine_server"), "quarantine");
    String target = envOrMap("TARGET_SERVER", values.get("target_server"), "v2-paper");
    String proxyMode = envOrMap("FPIXEL_PROXY_MODE", values.get("proxy_mode"), "v2");
    int proxyControlPort = parseInt(
        envOrMap("PROXY_CONTROL_PORT", values.get("proxy_control_port"), "25580"),
        25580
    );
    int timeoutMs = parseInt(
        envOrMap("FPIXEL_REQUEST_TIMEOUT_MS", values.get("request_timeout_ms"), "5000"),
        5000
    );

    return new BridgeConfig(
        trimTrailingSlash(apiBaseUrl),
        internalKey,
        quarantine,
        target,
        proxyMode,
        proxyControlPort,
        timeoutMs
    );
  }

  private static String stripComments(String line) {
    boolean inQuotes = false;
    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);
      if (c == '"' && (i == 0 || line.charAt(i - 1) != '\\')) {
        inQuotes = !inQuotes;
      } else if (c == '#' && !inQuotes) {
        return line.substring(0, i);
      }
    }
    return line;
  }

  private static String unquote(String val) {
    if (val.length() >= 2
        && ((val.startsWith("\"") && val.endsWith("\""))
            || (val.startsWith("'") && val.endsWith("'")))) {
      return val.substring(1, val.length() - 1);
    }
    return val;
  }

  private static String envOrMap(String envKey, String mapValue, String fallback) {
    String env = System.getenv(envKey);
    if (env != null && !env.isBlank()) {
      return env.trim();
    }
    if (mapValue != null && !mapValue.isBlank()) {
      return mapValue.trim();
    }
    return fallback;
  }

  private static int parseInt(String raw, int fallback) {
    try {
      int parsed = Integer.parseInt(raw.trim());
      return parsed > 0 ? parsed : fallback;
    } catch (NumberFormatException ignored) {
      return fallback;
    }
  }

  private static String trimTrailingSlash(String url) {
    String out = url.trim();
    while (out.endsWith("/")) {
      out = out.substring(0, out.length() - 1);
    }
    return out;
  }
}
