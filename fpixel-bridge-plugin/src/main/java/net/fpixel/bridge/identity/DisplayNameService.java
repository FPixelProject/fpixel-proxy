package net.fpixel.bridge.identity;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.player.TabListEntry;
import net.fpixel.bridge.session.AuthenticatedSession;
import net.fpixel.bridge.session.SessionManager;
import net.kyori.adventure.text.Component;

/**
 * Ensures authenticated players appear in tablist and chat under their canonical
 * fpixel_accounts username without [Java]/[Bedrock] or '.' prefixes.
 */
public final class DisplayNameService {
  private DisplayNameService() {}

  public static String canonicalDisplayName(String username) {
    return IdentityResolver.stripPrefixes(username);
  }

  public static Component canonicalDisplayComponent(String username) {
    return Component.text(canonicalDisplayName(username));
  }

  public static void syncPlayerTabName(
      ProxyServer server,
      Player authenticatedPlayer,
      String canonicalUsername
  ) {
    Component display = canonicalDisplayComponent(canonicalUsername);
    for (Player viewer : server.getAllPlayers()) {
      for (TabListEntry entry : viewer.getTabList().getEntries()) {
        if (entry.getProfile().getId().equals(authenticatedPlayer.getUniqueId())) {
          entry.setDisplayName(display);
        }
      }
    }
  }

  public static void syncViewerTabList(
      ProxyServer server,
      Player viewer,
      SessionManager sessionManager
  ) {
    for (TabListEntry entry : viewer.getTabList().getEntries()) {
      sessionManager
          .getSession(entry.getProfile().getId())
          .map(AuthenticatedSession::canonicalUsername)
          .ifPresent(name -> entry.setDisplayName(canonicalDisplayComponent(name)));
    }
  }
}
