package net.fpixel.bridge.v3;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import net.fpixel.bridge.v3.DynamicWorldRegistry.TransferResult;
import org.slf4j.Logger;

/**
 * Lightweight internal HTTP control API for dynamic Velocity world registration
 * and zero-restart player transfers triggered by fpixel-platform-core.
 */
public class ProxyControlServer {
  private final int port;
  private final String apiKey;
  private final DynamicWorldRegistry worldRegistry;
  private final Logger logger;
  private final Gson gson = new Gson();
  private HttpServer httpServer;

  public ProxyControlServer(
      int port,
      String apiKey,
      DynamicWorldRegistry worldRegistry,
      Logger logger
  ) {
    this.port = port;
    this.apiKey = apiKey == null ? "" : apiKey.trim();
    this.worldRegistry = worldRegistry;
    this.logger = logger;
  }

  public void start() throws IOException {
    httpServer = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
    httpServer.createContext("/health", this::handleHealth);
    httpServer.createContext("/internal/worlds/register", this::handleRegisterWorld);
    httpServer.createContext("/internal/players/transfer", this::handleTransferPlayer);
    httpServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    httpServer.start();
    logger.info("FPixel v3 proxy control API listening on 0.0.0.0:{}", port);
  }

  public void stop() {
    if (httpServer != null) {
      httpServer.stop(0);
    }
  }

  private void handleHealth(HttpExchange exchange) throws IOException {
    if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
      sendJson(exchange, 405, Map.of("error", "METHOD_NOT_ALLOWED"));
      return;
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", "ok");
    body.put("mode", "v3");
    body.put("worlds_registered", worldRegistry.listWorldServers().size());
    sendJson(exchange, 200, body);
  }

  private void handleRegisterWorld(HttpExchange exchange) throws IOException {
    if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
      sendJson(exchange, 405, Map.of("error", "METHOD_NOT_ALLOWED"));
      return;
    }
    if (!authorize(exchange)) {
      return;
    }
    try {
      JsonObject json = readJson(exchange);
      String worldId = getString(json, "world_id");
      String host = getString(json, "host");
      int portNum = json.has("port") ? json.get("port").getAsInt() : 25565;
      if (worldId == null || host == null || portNum <= 0 || portNum > 65535) {
        sendJson(exchange, 400, Map.of("error", "INVALID_REQUEST", "message", "world_id, host and valid port are required"));
        return;
      }
      RegisteredServer registered = worldRegistry.registerOrUpdateWorld(worldId, host, portNum);
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("registered", true);
      body.put("server_name", registered.getServerInfo().getName());
      body.put("host", host);
      body.put("port", portNum);
      sendJson(exchange, 200, body);
    } catch (Exception ex) {
      logger.warn("registerWorld error: {}", ex.getMessage());
      sendJson(exchange, 400, Map.of("error", "BAD_REQUEST", "message", String.valueOf(ex.getMessage())));
    }
  }

  private void handleTransferPlayer(HttpExchange exchange) throws IOException {
    if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
      sendJson(exchange, 405, Map.of("error", "METHOD_NOT_ALLOWED"));
      return;
    }
    if (!authorize(exchange)) {
      return;
    }
    try {
      JsonObject json = readJson(exchange);
      String fpixelUuidRaw = getString(json, "fpixel_uuid");
      String username = getString(json, "username");
      String worldId = getString(json, "world_id");
      String host = getString(json, "host");
      int portNum = json.has("port") ? json.get("port").getAsInt() : 25565;
      if (worldId == null || host == null || portNum <= 0 || portNum > 65535) {
        sendJson(exchange, 400, Map.of("error", "INVALID_REQUEST", "message", "world_id, host and valid port are required"));
        return;
      }
      UUID fpixelUuid = null;
      if (fpixelUuidRaw != null && !fpixelUuidRaw.isBlank()) {
        fpixelUuid = UUID.fromString(fpixelUuidRaw.trim());
      }
      TransferResult result = worldRegistry.transferOrQueue(fpixelUuid, username, worldId, host, portNum);
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("transferred", result.transferred());
      body.put("online", result.online());
      body.put("server_name", result.serverName());
      sendJson(exchange, 200, body);
    } catch (Exception ex) {
      logger.warn("transferPlayer error: {}", ex.getMessage());
      sendJson(exchange, 400, Map.of("error", "BAD_REQUEST", "message", String.valueOf(ex.getMessage())));
    }
  }

  private boolean authorize(HttpExchange exchange) throws IOException {
    if (apiKey.isEmpty()) {
      sendJson(exchange, 503, Map.of("error", "INTERNAL_API_DISABLED"));
      return false;
    }
    String provided = exchange.getRequestHeaders().getFirst("X-Internal-Api-Key");
    if (provided == null
        || !MessageDigest.isEqual(
            provided.trim().getBytes(StandardCharsets.UTF_8),
            apiKey.getBytes(StandardCharsets.UTF_8))) {
      sendJson(exchange, 401, Map.of("error", "UNAUTHORIZED"));
      return false;
    }
    return true;
  }

  private JsonObject readJson(HttpExchange exchange) throws IOException {
    try (InputStream in = exchange.getRequestBody()) {
      String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
      if (raw.isEmpty()) {
        return new JsonObject();
      }
      return JsonParser.parseString(raw).getAsJsonObject();
    }
  }

  private static String getString(JsonObject obj, String key) {
    if (!obj.has(key) || obj.get(key).isJsonNull()) {
      return null;
    }
    String val = obj.get(key).getAsString().trim();
    return val.isEmpty() ? null : val;
  }

  private void sendJson(HttpExchange exchange, int status, Map<String, ?> payload) throws IOException {
    byte[] bytes = gson.toJson(payload).getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }
}
