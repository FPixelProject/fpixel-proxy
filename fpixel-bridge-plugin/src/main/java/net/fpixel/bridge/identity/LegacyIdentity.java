package net.fpixel.bridge.identity;

/**
 * Resolved legacy Java or Bedrock/Floodgate identity for /claim and registration.
 */
public record LegacyIdentity(
    String clientType,
    String legacyUuid,
    String externalUsername,
    String cleanedUsername
) {}
