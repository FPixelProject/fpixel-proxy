package net.fpixel.bridge.session;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe session and quarantine state store for connected Velocity players.
 */
public class SessionManager {
  private static final Set<String> QUARANTINE_ALLOWED_COMMANDS = Set.of("register", "login");

  private final ConcurrentHashMap<UUID, AuthenticatedSession> sessions = new ConcurrentHashMap<>();

  public boolean isAuthenticated(UUID playerUuid) {
    return playerUuid != null && sessions.containsKey(playerUuid);
  }

  public Optional<AuthenticatedSession> getSession(UUID playerUuid) {
    if (playerUuid == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(sessions.get(playerUuid));
  }

  public void authenticate(UUID playerUuid, AuthenticatedSession session) {
    if (playerUuid == null || session == null) {
      throw new IllegalArgumentException("playerUuid and session must be non-null");
    }
    sessions.put(playerUuid, session);
  }

  public void markClaimed(UUID playerUuid) {
    sessions.computeIfPresent(playerUuid, (uuid, existing) -> existing.withLegacyClaimed(true));
  }

  public void invalidate(UUID playerUuid) {
    if (playerUuid != null) {
      sessions.remove(playerUuid);
    }
  }

  /**
   * While quarantined (unauthenticated), players may only execute /register and /login.
   * /claim and all backend commands remain blocked until authenticated.
   */
  public boolean isCommandAllowedWhileQuarantined(String rawCommand) {
    if (rawCommand == null) {
      return false;
    }
    String trimmed = rawCommand.trim();
    if (trimmed.startsWith("/")) {
      trimmed = trimmed.substring(1).trim();
    }
    if (trimmed.isEmpty()) {
      return false;
    }
    int space = trimmed.indexOf(' ');
    String root = (space >= 0 ? trimmed.substring(0, space) : trimmed).toLowerCase(Locale.ROOT);
    return QUARANTINE_ALLOWED_COMMANDS.contains(root);
  }
}
