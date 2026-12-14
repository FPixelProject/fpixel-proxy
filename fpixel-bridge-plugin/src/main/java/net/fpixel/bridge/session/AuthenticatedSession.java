package net.fpixel.bridge.session;

import net.fpixel.bridge.identity.LegacyIdentity;

/**
 * Active authenticated FPixel v3 session bound to a Velocity player connection.
 */
public record AuthenticatedSession(
    String fpixelUuid,
    String canonicalUsername,
    String accessToken,
    LegacyIdentity legacyIdentity,
    boolean legacyClaimed
) {
  public AuthenticatedSession withLegacyClaimed(boolean claimed) {
    return new AuthenticatedSession(
        fpixelUuid,
        canonicalUsername,
        accessToken,
        legacyIdentity,
        claimed
    );
  }
}
