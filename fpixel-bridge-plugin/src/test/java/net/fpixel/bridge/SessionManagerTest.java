package net.fpixel.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.fpixel.bridge.identity.LegacyIdentity;
import net.fpixel.bridge.session.AuthenticatedSession;
import net.fpixel.bridge.session.SessionManager;
import org.junit.jupiter.api.Test;

class SessionManagerTest {
  @Test
  void enforcesQuarantineCommandsAndSessionLifecycle() {
    SessionManager manager = new SessionManager();
    UUID playerUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    // Unauthenticated player starts quarantined
    assertFalse(manager.isAuthenticated(playerUuid));
    assertTrue(manager.getSession(playerUuid).isEmpty());

    // Only /register and /login are allowed while quarantined (/claim is blocked!)
    assertTrue(manager.isCommandAllowedWhileQuarantined("register test@fpixel.net secret123"));
    assertTrue(manager.isCommandAllowedWhileQuarantined("/LOGIN secret123"));
    assertFalse(manager.isCommandAllowedWhileQuarantined("claim"));
    assertFalse(manager.isCommandAllowedWhileQuarantined("/server v2-paper"));
    assertFalse(manager.isCommandAllowedWhileQuarantined("msg JayV hello"));
    assertFalse(manager.isCommandAllowedWhileQuarantined(""));

    // Authenticate
    AuthenticatedSession session = new AuthenticatedSession(
        "01941234-5678-7abc-8def-0123456789ab",
        "JayV",
        "jwt-token",
        new LegacyIdentity("java", playerUuid.toString(), "JayV_Legacy", "JayV_Legacy"),
        false
    );
    manager.authenticate(playerUuid, session);
    assertTrue(manager.isAuthenticated(playerUuid));
    assertEquals("JayV", manager.getSession(playerUuid).orElseThrow().canonicalUsername());
    assertFalse(manager.getSession(playerUuid).orElseThrow().legacyClaimed());

    // Mark claimed
    manager.markClaimed(playerUuid);
    assertTrue(manager.getSession(playerUuid).orElseThrow().legacyClaimed());

    // Disconnect invalidates session
    manager.invalidate(playerUuid);
    assertFalse(manager.isAuthenticated(playerUuid));
  }
}
