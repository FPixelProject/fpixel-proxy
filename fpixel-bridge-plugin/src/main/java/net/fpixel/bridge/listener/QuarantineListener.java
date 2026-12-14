package net.fpixel.bridge.listener;

import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import java.util.Optional;
import net.fpixel.bridge.config.BridgeConfig;
import net.fpixel.bridge.identity.DisplayNameService;
import net.fpixel.bridge.session.SessionManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * Enforces lobby quarantine until a player logs in or registers against fpixel-platform-core,
 * and keeps TabList/chat names aligned with canonical fpixel_accounts usernames.
 */
public class QuarantineListener {
  private final ProxyServer server;
  private final BridgeConfig config;
  private final SessionManager sessionManager;

  public QuarantineListener(
      ProxyServer server,
      BridgeConfig config,
      SessionManager sessionManager
  ) {
    this.server = server;
    this.config = config;
    this.sessionManager = sessionManager;
  }

  @Subscribe(order = PostOrder.FIRST)
  public void onChooseInitialServer(PlayerChooseInitialServerEvent event) {
    Player player = event.getPlayer();
    if (!sessionManager.isAuthenticated(player.getUniqueId())) {
      Optional<RegisteredServer> quarantine = server.getServer(config.quarantineServer());
      quarantine.ifPresent(event::setInitialServer);
    }
  }

  @Subscribe(order = PostOrder.FIRST)
  public void onServerPreConnect(ServerPreConnectEvent event) {
    Player player = event.getPlayer();
    if (sessionManager.isAuthenticated(player.getUniqueId())) {
      return;
    }
    String targetName = event.getOriginalServer().getServerInfo().getName();
    if (!targetName.equalsIgnoreCase(config.quarantineServer())) {
      event.setResult(ServerPreConnectEvent.ServerResult.denied());
      sendQuarantinePrompt(player);
    }
  }

  @Subscribe(order = PostOrder.FIRST)
  public void onPlayerChat(PlayerChatEvent event) {
    Player player = event.getPlayer();
    if (!sessionManager.isAuthenticated(player.getUniqueId())) {
      event.setResult(PlayerChatEvent.ChatResult.denied());
      sendQuarantinePrompt(player);
      return;
    }

    sessionManager.getSession(player.getUniqueId()).ifPresent(session -> {
      DisplayNameService.syncPlayerTabName(server, player, session.canonicalUsername());
    });
  }

  @Subscribe(order = PostOrder.FIRST)
  public void onCommandExecute(CommandExecuteEvent event) {
    if (!(event.getCommandSource() instanceof Player player)) {
      return;
    }
    if (sessionManager.isAuthenticated(player.getUniqueId())) {
      return;
    }
    if (!sessionManager.isCommandAllowedWhileQuarantined(event.getCommand())) {
      event.setResult(CommandExecuteEvent.CommandResult.denied());
      sendQuarantinePrompt(player);
    }
  }

  @Subscribe
  public void onServerPostConnect(ServerPostConnectEvent event) {
    Player player = event.getPlayer();
    if (!sessionManager.isAuthenticated(player.getUniqueId())) {
      sendQuarantinePrompt(player);
      return;
    }
    sessionManager.getSession(player.getUniqueId()).ifPresent(session -> {
      DisplayNameService.syncPlayerTabName(server, player, session.canonicalUsername());
      DisplayNameService.syncViewerTabList(server, player, sessionManager);
    });
  }

  @Subscribe
  public void onDisconnect(DisconnectEvent event) {
    sessionManager.invalidate(event.getPlayer().getUniqueId());
  }

  private void sendQuarantinePrompt(Player player) {
    player.sendMessage(
        Component.text(
            "Je bent nog niet ingelogd op FPixel v3. Gebruik /login <wachtwoord> of /register <email> <wachtwoord>.",
            NamedTextColor.YELLOW
        )
    );
  }
}
