package net.fpixel.bridge.api;

import com.google.gson.annotations.SerializedName;

/**
 * Immutable DTOs matching fpixel-platform-core HTTP responses and fpixel-contracts v0.1.0.
 */
public final class ApiModels {
  private ApiModels() {}

  public record AccountDto(
      @SerializedName("fpixel_uuid") String fpixelUuid,
      String username,
      String email,
      @SerializedName("created_at") String createdAt
  ) {}

  public record SessionDto(
      @SerializedName("token_id") String tokenId,
      @SerializedName("fpixel_uuid") String fpixelUuid,
      @SerializedName("token_type") String tokenType,
      @SerializedName("access_token") String accessToken,
      @SerializedName("expires_at") String expiresAt
  ) {}

  public record AuthResponse(
      AccountDto account,
      SessionDto session,
      @SerializedName("refresh_token") String refreshToken
  ) {}

  public record LinkedClientDto(
      @SerializedName("link_id") String linkId,
      @SerializedName("fpixel_uuid") String fpixelUuid,
      @SerializedName("client_type") String clientType,
      @SerializedName("external_id") String externalId,
      @SerializedName("external_username") String externalUsername,
      @SerializedName("legacy_source") String legacySource,
      @SerializedName("created_at") String createdAt,
      @SerializedName("verified_at") String verifiedAt
  ) {}

  public record ApiError(
      String error,
      String message
  ) {}

  public record ApiResult<T>(
      int statusCode,
      T data,
      ApiError error
  ) {
    public boolean isSuccess() {
      return statusCode >= 200 && statusCode < 300 && data != null;
    }
  }
}
