package net.fpixel.bridge.identity;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;

/**
 * Resolves Java vs. Bedrock/Floodgate identities and strips [Java]/[Bedrock]/'.' prefixes.
 */
public final class IdentityResolver {
  private static final Pattern TAG_PREFIX_RE =
      Pattern.compile("^(?:\\[(?:java|bedrock)\\]\\s*)+", Pattern.CASE_INSENSITIVE);

  private IdentityResolver() {}

  /**
   * Removes legacy [Java], [Bedrock], and Floodgate '.' prefixes so usernames stay clean.
   */
  public static String stripPrefixes(String rawUsername) {
    if (rawUsername == null) {
      return "";
    }
    String cleaned = TAG_PREFIX_RE.matcher(rawUsername.trim()).replaceFirst("").trim();
    while (cleaned.startsWith(".")) {
      cleaned = cleaned.substring(1);
    }
    return cleaned.trim();
  }

  /**
   * Extracts an unsigned decimal Xbox XUID from a Floodgate UUID (00000000-0000-0000-xxxx-xxxxxxxxxxxx).
   */
  public static Optional<String> extractFloodgateXuid(UUID uuid) {
    if (uuid == null) {
      return Optional.empty();
    }
    if (uuid.getMostSignificantBits() == 0L && uuid.getLeastSignificantBits() != 0L) {
      return Optional.of(Long.toUnsignedString(uuid.getLeastSignificantBits()));
    }
    return Optional.empty();
  }

  /**
   * Resolves a player's legacy client_type ("java" | "bedrock") and canonical external_id.
   * Uses FloodgateApi when present at runtime and falls back cleanly to Floodgate UUID decoding.
   */
  public static LegacyIdentity resolve(UUID playerUuid, String rawUsername) {
    String clean = stripPrefixes(rawUsername);

    Optional<FloodgatePlayer> floodgatePlayer = lookupFloodgatePlayer(playerUuid);
    if (floodgatePlayer.isPresent()) {
      FloodgatePlayer fg = floodgatePlayer.get();
      String xuid = fg.getXuid();
      String fgName = stripPrefixes(fg.getCorrectUsername());
      String cleaned = fgName.isEmpty() ? clean : fgName;
      return new LegacyIdentity("bedrock", xuid, rawUsername, cleaned);
    }

    Optional<String> decodedXuid = extractFloodgateXuid(playerUuid);
    if (decodedXuid.isPresent()) {
      return new LegacyIdentity("bedrock", decodedXuid.get(), rawUsername, clean);
    }

    return new LegacyIdentity("java", playerUuid.toString().toLowerCase(), rawUsername, clean);
  }

  private static Optional<FloodgatePlayer> lookupFloodgatePlayer(UUID playerUuid) {
    try {
      FloodgateApi api = FloodgateApi.getInstance();
      if (api == null) {
        return Optional.empty();
      }
      return Optional.ofNullable(api.getPlayer(playerUuid));
    } catch (Throwable ignored) {
      // Floodgate not loaded (e.g. unit tests or Java-only proxy)
      return Optional.empty();
    }
  }
}
