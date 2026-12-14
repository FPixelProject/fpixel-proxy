package net.fpixel.bridge.command;

import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.fpixel.bridge.api.ApiModels.AuthResponse;
import net.fpixel.bridge.api.PlatformApiClient;
import net.fpixel.bridge.config.BridgeConfig;
import net.fpixel.bridge.identity.DisplayNameService;
import net.fpixel.bridge.identity.IdentityResolver;
import net.fpixel.bridge.identity.LegacyIdentity;
import net.fpixel.bridge.session.AuthenticatedSession;
import net.fpixel.bridge.session.SessionManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;

/**
 * /login <wachtwoord> (or /login <username|email> <wachtwoord>)
 * Authenticates against POST /auth/login and releases the player from quarantine.
 */
public class LoginCommand implements SimpleCommand {
  private final ProxyServer server;
  private final BridgeConfig config;
  private final PlatformApiClient apiClient;
  private final SessionManager sessionManager;
  private final Logger logger;

  public LoginCommand(
      ProxyServer server,
      BridgeConfig config,
      PlatformApiClient apiClient,
      SessionManager sessionManager,
      Logger logger
  ) {
    this.server = server;
    this.config = config;
    this.apiClient = apiClient;
    this.sessionManager = sessionManager;
    this.logger = logger;
  }

  @Override
  public void execute(Invocation invocation) {
    if (!(invocation.source() instanceof Player player)) {
      invocation.source().sendMessage(Component.text("Dit commando is alleen voor spelers."));
      return;
    }

    if (sessionManager.isAuthenticated(player.getUniqueId())) {
      player.sendMessage(
          Component.text("Je bent al ingelogd op FPixel v3.", NamedTextColor.GREEN)
      );
      return;
    }

    String[] args = invocation.arguments();
    if (args.length < 1) {
      player.sendMessage(
          Component.text("Gebruik: /login <wachtwoord> (of /login <email|username> <wachtwoord>)", NamedTextColor.RED)
      );
      return;
    }

    LegacyIdentity legacy = IdentityResolver.resolve(player.getUniqueId(), player.getUsername());
    String identifier = args.length >= 2 ? args[0].trim() : legacy.cleanedUsername();
    String password = args.length >= 2 ? args[1] : args[0];

    player.sendMessage(Component.text("Inloggen bij FPixel v3...", NamedTextColor.GRAY));

    apiClient
        .loginAsync(identifier, password, "velocity-proxy", "linux")
        .whenComplete((result, throwable) -> {
          if (throwable != null) {
            logger.error("Login call failed for {}", player.getUsername(), throwable);
            player.sendMessage(
                Component.text("Kan FPixel API niet bereiken. Probeer het later opnieuw.", NamedTextColor.RED)
            );
            return;
          }

          if (!result.isSuccess()) {
            String msg = result.error() != null ? result.error().message() : "Ongeldige gegevens.";
            player.sendMessage(Component.text("Inloggen mislukt: " + msg, NamedTextColor.RED));
            return;
          }

          AuthResponse auth = result.data();
          String canonicalUsername = DisplayNameService.canonicalDisplayName(auth.account().username());

          AuthenticatedSession session = new AuthenticatedSession(
              auth.account().fpixelUuid(),
              canonicalUsername,
              auth.session().accessToken(),
              legacy,
              false
          );
          sessionManager.authenticate(player.getUniqueId(), session);
          DisplayNameService.syncPlayerTabName(server, player, canonicalUsername);

          player.sendMessage(
              Component.text(
                  "Ingelogd als " + canonicalUsername + "! Gebruik /claim om dit Java/Bedrock-profiel te koppelen.",
                  NamedTextColor.GREEN
              )
          );

          server.getServer(config.targetServer()).ifPresent(target -> {
            if (!player.getCurrentServer()
                .map(s -> s.getServerInfo().getName().equalsIgnoreCase(config.targetServer()))
                .orElse(false)) {
              player.createConnectionRequest(target).fireAndForget();
            }
          });
        });
  }
}
