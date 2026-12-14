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
 * /register <email> <wachtwoord>
 * Creates a canonical FPixelAccount via POST /auth/register and releases the player from quarantine.
 */
public class RegisterCommand implements SimpleCommand {
  private final ProxyServer server;
  private final BridgeConfig config;
  private final PlatformApiClient apiClient;
  private final SessionManager sessionManager;
  private final Logger logger;

  public RegisterCommand(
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
          Component.text("Je bent al ingelogd. Gebruik /claim om je v2-profiel te koppelen.", NamedTextColor.GREEN)
      );
      return;
    }

    String[] args = invocation.arguments();
    if (args.length < 2) {
      player.sendMessage(
          Component.text("Gebruik: /register <email> <wachtwoord>", NamedTextColor.RED)
      );
      return;
    }

    String email = args[0].trim();
    String password = args[1];
    LegacyIdentity legacy = IdentityResolver.resolve(player.getUniqueId(), player.getUsername());
    String desiredUsername = legacy.cleanedUsername();

    player.sendMessage(Component.text("FPixel v3 account wordt aangemaakt...", NamedTextColor.GRAY));

    apiClient
        .registerAsync(desiredUsername, email, password, "velocity-proxy", "linux")
        .whenComplete((result, throwable) -> {
          if (throwable != null) {
            logger.error("Register call failed for {}", player.getUsername(), throwable);
            player.sendMessage(
                Component.text("Kan FPixel API niet bereiken. Probeer het later opnieuw.", NamedTextColor.RED)
            );
            return;
          }

          if (!result.isSuccess()) {
            String msg = result.error() != null ? result.error().message() : "Registratie mislukt.";
            player.sendMessage(Component.text("Registratie mislukt: " + msg, NamedTextColor.RED));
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
                  "Welkom " + canonicalUsername + "! Account aangemaakt. Gebruik /claim om je v2-profiel te koppelen.",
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
