package net.fpixel.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import net.fpixel.bridge.api.PlatformApiClient;
import net.fpixel.bridge.api.PlatformApiClient.YggdrasilProfileResult;
import net.fpixel.bridge.v3.DynamicWorldRegistry;
import org.junit.jupiter.api.Test;

class YggdrasilProfileClientTest {
  @Test
  void fetchesSignedYggdrasilProfileAndFormatsWorldName() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    int port = server.getAddress().getPort();
    String compact = "a747e0186141486e90a4659a097178fb";

    server.createContext("/api/profiles/minecraft", exchange -> {
      byte[] body = ("[{\"id\":\"" + compact + "\",\"name\":\"SkinPlayer\"}]")
          .getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, body.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(body);
      }
    });

    server.createContext("/sessionserver/session/minecraft/profile/" + compact, exchange -> {
      byte[] body = ("{\"id\":\"" + compact + "\",\"name\":\"SkinPlayer\",\"properties\":[{\"name\":\"textures\",\"value\":\"abc\",\"signature\":\"sig\"}]}")
          .getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, body.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(body);
      }
    });

    server.start();
    try {
      PlatformApiClient client = new PlatformApiClient("http://127.0.0.1:" + port, "key", 3000);
      Optional<YggdrasilProfileResult> res = client.fetchYggdrasilProfileByUsername("SkinPlayer");
      assertTrue(res.isPresent());
      assertEquals(UUID.fromString("a747e018-6141-486e-90a4-659a097178fb"), res.get().uuid());
      assertEquals("SkinPlayer", res.get().name());
      assertEquals(1, res.get().properties().size());
      assertEquals("textures", res.get().properties().get(0).getName());
      assertEquals("sig", res.get().properties().get(0).getSignature());
      assertEquals(
          "world-22222222-2222-4222-8222-222222222201",
          DynamicWorldRegistry.serverNameForWorld("22222222-2222-4222-8222-222222222201")
      );
    } finally {
      server.stop(0);
    }
  }
}
