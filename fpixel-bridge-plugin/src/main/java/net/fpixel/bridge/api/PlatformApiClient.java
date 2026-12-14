package net.fpixel.bridge.api;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fpixel.bridge.api.ApiModels.ApiError;
import net.fpixel.bridge.api.ApiModels.ApiResult;
import net.fpixel.bridge.api.ApiModels.AuthResponse;
import net.fpixel.bridge.api.ApiModels.LinkedClientDto;

/**
 * Non-blocking HTTP client communicating with fpixel-platform-core.
 */
public class PlatformApiClient {
  private final String baseUrl;
  private final String internalApiKey;
  private final Duration timeout;
  private final HttpClient httpClient;
  private final Gson gson;

  public PlatformApiClient(String baseUrl, String internalApiKey, int requestTimeoutMs) {
    this.baseUrl = trimTrailingSlash(baseUrl);
    this.internalApiKey = internalApiKey == null ? "" : internalApiKey.trim();
    this.timeout = Duration.ofMillis(Math.max(1000, requestTimeoutMs));
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(this.timeout)
        .build();
    this.gson = new Gson();
  }

  public CompletableFuture<ApiResult<AuthResponse>> registerAsync(
      String username,
      String email,
      String password,
      String deviceId,
      String os
  ) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("username", username);
    body.put("email", email);
    body.put("password", password);
    body.put("device_id", deviceId);
    body.put("os", os);
    return postJsonAsync("/auth/register", body, null, AuthResponse.class);
  }

  public CompletableFuture<ApiResult<AuthResponse>> loginAsync(
      String identifier,
      String password,
      String deviceId,
      String os
  ) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("identifier", identifier);
    body.put("password", password);
    body.put("device_id", deviceId);
    body.put("os", os);
    return postJsonAsync("/auth/login", body, null, AuthResponse.class);
  }

  public CompletableFuture<ApiResult<LinkedClientDto>> claimLegacyClientAsync(
      String fpixelUuid,
      String clientType,
      String legacyUuid,
      String externalUsername
  ) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("fpixel_uuid", fpixelUuid);
    body.put("client_type", clientType);
    body.put("legacy_uuid", legacyUuid);
    body.put("external_username", externalUsername);
    body.put("legacy_source", "fpixel_v2");
    return postJsonAsync("/internal/v2/claim", body, internalApiKey, LinkedClientDto.class);
  }

  public ApiResult<AuthResponse> register(
      String username,
      String email,
      String password,
      String deviceId,
      String os
  ) throws IOException, InterruptedException {
    return unwrap(registerAsync(username, email, password, deviceId, os));
  }

  public ApiResult<AuthResponse> login(
      String identifier,
      String password,
      String deviceId,
      String os
  ) throws IOException, InterruptedException {
    return unwrap(loginAsync(identifier, password, deviceId, os));
  }

  public ApiResult<LinkedClientDto> claimLegacyClient(
      String fpixelUuid,
      String clientType,
      String legacyUuid,
      String externalUsername
  ) throws IOException, InterruptedException {
    return unwrap(claimLegacyClientAsync(fpixelUuid, clientType, legacyUuid, externalUsername));
  }

  private <T> CompletableFuture<ApiResult<T>> postJsonAsync(
      String path,
      Map<String, Object> payload,
      String apiKeyHeader,
      Class<T> responseType
  ) {
    String jsonBody = gson.toJson(payload);
    HttpRequest.Builder builder = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .timeout(timeout)
        .header("Content-Type", "application/json")
        .header("Accept", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));

    if (apiKeyHeader != null && !apiKeyHeader.isBlank()) {
      builder.header("X-Internal-Api-Key", apiKeyHeader);
    }

    return httpClient
        .sendAsync(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        .thenApply(response -> parseResponse(response.statusCode(), response.body(), responseType));
  }

  private <T> ApiResult<T> parseResponse(int statusCode, String body, Class<T> responseType) {
    if (statusCode >= 200 && statusCode < 300) {
      T parsed = gson.fromJson(body, responseType);
      return new ApiResult<>(statusCode, parsed, null);
    }
    ApiError err = null;
    if (body != null && !body.isBlank()) {
      try {
        err = gson.fromJson(body, ApiError.class);
      } catch (JsonParseException ignored) {
        err = new ApiError("HTTP_" + statusCode, body);
      }
    }
    if (err == null || err.error() == null) {
      err = new ApiError("HTTP_" + statusCode, body == null || body.isBlank() ? "Request failed" : body);
    }
    return new ApiResult<>(statusCode, null, err);
  }

  private static <T> T unwrap(CompletableFuture<T> future) throws IOException, InterruptedException {
    try {
      return future.get();
    } catch (java.util.concurrent.ExecutionException ex) {
      if (ex.getCause() instanceof IOException io) {
        throw io;
      }
      throw new IOException("API request failed", ex.getCause());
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
