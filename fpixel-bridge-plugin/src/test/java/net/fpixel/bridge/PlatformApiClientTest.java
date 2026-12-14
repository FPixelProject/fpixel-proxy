package net.fpixel.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import net.fpixel.bridge.api.ApiModels.ApiResult;
import net.fpixel.bridge.api.ApiModels.AuthResponse;
import net.fpixel.bridge.api.ApiModels.LinkedClientDto;
import net.fpixel.bridge.api.PlatformApiClient;
import org.junit.jupiter.api.Test;

class PlatformApiClientTest {
  @Test
  void handlesRegisterLoginClaimAndConflictResponses() throws Exception {
    AtomicReference<String> capturedApiKey = new AtomicReference<>();
    AtomicReference<String> capturedBody = new AtomicReference<>();

    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/auth/register", exchange -> {
      byte[] body = exchange.getRequestBody().readAllBytes();
      capturedBody.set(new String(body, StandardCharsets.UTF_8));
      respondJson(
          exchange,
          201,
          """
          {
            "account": {
              "fpixel_uuid": "01941234-5678-7abc-8def-0123456789ab",
              "username": "JayV",
              "email": "jay@fpixel.net",
              "created_at": "2026-12-14T22:00:00Z"
            },
            "session": {
              "token_id": "01941234-aaaa-7abc-8def-0123456789ab",
              "fpixel_uuid": "01941234-5678-7abc-8def-0123456789ab",
              "token_type": "Bearer",
              "access_token": "eyJhbGciOiJIUzI1NiJ9.test.sig",
              "expires_at": "2026-12-14T22:15:00Z"
            },
            "refresh_token": "refresh-abc"
          }
          """
      );
    });

    server.createContext("/auth/login", exchange -> respondJson(
        exchange,
        200,
        """
        {
          "account": {
            "fpixel_uuid": "01941234-5678-7abc-8def-0123456789ab",
            "username": "JayV",
            "email": "jay@fpixel.net",
            "created_at": "2026-12-14T22:00:00Z"
          },
          "session": {
            "token_id": "01941234-bbbb-7abc-8def-0123456789ab",
            "fpixel_uuid": "01941234-5678-7abc-8def-0123456789ab",
            "token_type": "Bearer",
            "access_token": "eyJhbGciOiJIUzI1NiJ9.login.sig",
            "expires_at": "2026-12-14T22:15:00Z"
          },
          "refresh_token": "refresh-def"
        }
        """
    ));

    server.createContext("/internal/v2/claim", exchange -> {
      capturedApiKey.set(exchange.getRequestHeaders().getFirst("X-Internal-Api-Key"));
      String req = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      if (req.contains("already-claimed")) {
        respondJson(
            exchange,
            409,
            """
            {
              "error": "LEGACY_CLIENT_ALREADY_CLAIMED",
              "message": "This legacy client has already been claimed by another FPixel account"
            }
            """
        );
        return;
      }
      respondJson(
          exchange,
          201,
          """
          {
            "link_id": "01941234-cccc-7abc-8def-0123456789ab",
            "fpixel_uuid": "01941234-5678-7abc-8def-0123456789ab",
            "client_type": "bedrock",
            "external_id": "2535412345678901",
            "external_username": ".JayV",
            "legacy_source": "fpixel_v2",
            "created_at": "2026-12-14T22:05:00Z",
            "verified_at": "2026-12-14T22:05:00Z"
          }
          """
      );
    });

    server.start();
    try {
      String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
      PlatformApiClient client = new PlatformApiClient(baseUrl, "secret-internal-key", 3000);

      ApiResult<AuthResponse> reg = client.register("JayV", "jay@fpixel.net", "Pass12345!", "velocity-proxy", "linux");
      assertTrue(reg.isSuccess());
      assertEquals(201, reg.statusCode());
      assertEquals("JayV", reg.data().account().username());
      assertTrue(capturedBody.get().contains("\"email\":\"jay@fpixel.net\""));

      ApiResult<AuthResponse> login = client.login("JayV", "Pass12345!", "velocity-proxy", "linux");
      assertTrue(login.isSuccess());
      assertEquals("01941234-5678-7abc-8def-0123456789ab", login.data().account().fpixelUuid());

      ApiResult<LinkedClientDto> claim = client.claimLegacyClient(
          "01941234-5678-7abc-8def-0123456789ab",
          "bedrock",
          "2535412345678901",
          ".JayV"
      );
      assertTrue(claim.isSuccess());
      assertEquals(201, claim.statusCode());
      assertEquals("secret-internal-key", capturedApiKey.get());
      assertEquals("2535412345678901", claim.data().externalId());

      ApiResult<LinkedClientDto> conflict = client.claimLegacyClient(
          "01941234-5678-7abc-8def-0123456789ab",
          "java",
          "already-claimed",
          "OldUser"
      );
      assertFalse(conflict.isSuccess());
      assertEquals(409, conflict.statusCode());
      assertEquals("LEGACY_CLIENT_ALREADY_CLAIMED", conflict.error().error());
    } finally {
      server.stop(0);
    }
  }

  private static void respondJson(
      com.sun.net.httpserver.HttpExchange exchange,
      int status,
      String json
  ) throws IOException {
    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
