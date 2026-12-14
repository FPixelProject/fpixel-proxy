package net.fpixel.bridge.command;

import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import java.util.Optional;
import net.fpixel.bridge.api.ApiModels.LinkedClientDto;
import net.fpixel.bridge.api.PlatformApiClient;
import net.fpixel.bridge.identity.LegacyIdentity;
import net.fpixel.bridge.session.AuthenticatedSession;
import net.fpixel.bridge.session.SessionManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;

/**
 * /claim
 * Links the authenticated player's current Java UUID or Bedrock/Floodgate XUID
 * to their central fpixel_uuid via POST /internal/v2/claim.
 */
public class ClaimCommand implements SimpleCommand {
  private final PlatformApiClient apiClient;
  private final SessionManager sessionManager;
  private final Logger logger;

  public ClaimCommand(
      PlatformApiClient apiClient,
      SessionManager sessionManager,
      Logger logger
  ) {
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

    Optional<AuthenticatedSession> maybeSession = sessionManager.getSession(player.getUniqueId());
    if (maybeSession.isEmpty()) {
      player.sendMessage(
          Component.text(
              "Log eerst in met /login <wachtwoord> of maak een account aan met /register <email> <wachtwoord>.",
              NamedTextColor.RED
          )
      );
      return;
    }

    AuthenticatedSession session = maybeSession.get();
    if (session.legacyClaimed()) {
      player.sendMessage(
          Component.text("Dit legacy-profiel is in deze sessie al gekoppeld aan je FPixel v3 account.", NamedTextColor.YELLOW)
      );
      return;
    }

    LegacyIdentity legacy = session.legacyIdentity();
    player.sendMessage(
        Component.text("Legacy-profiel wordt gekoppeld aan je FPixel v3 account...", NamedTextColor.GRAY)
    );

    apiClient
        .claimLegacyClientAsync(
            session.fpixelUuid(),
            legacy.clientType(),
            legacy.legacyUuid(),
            legacy.externalUsername()
        )
        .whenComplete((result, throwable) -> {
          if (throwable != null) {
            logger.error("Claim call failed for {}", player.getUsername(), throwable);
            player.sendMessage(
                Component.text("Kan FPixel claim-service niet bereiken. Probeer het later opnieuw.", NamedTextColor.RED)
            );
            return;
          }

          if (result.isSuccess()) {
            LinkedClientDto linked = result.data();
            sessionManager.markClaimed(player.getUniqueId());
            player.sendMessage(
                Component.text(
                    "Profiel succesvol gekoppeld (" + linked.clientType() + ") aan FPixel-account "
                        + session.canonicalUsername() + "!",
                    NamedTextColor.GREEN
                )
            );
            return;
          }

          String code = result.error() != null ? result.error().error() : "UNKNOWN";
          if ("ALREADY_CLAIMED_BY_ACCOUNT".equals(code)) {
            sessionManager.markClaimed(player.getUniqueId());
            player.sendMessage(
                Component.text("Dit legacy-profiel was al gekoppeld aan jouw FPixel v3 account.", NamedTextColor.YELLOW)
            );
          } else if ("LEGACY_CLIENT_ALREADY_CLAIMED".equals(code)) {
            player.sendMessage(
                Component.text("Dit legacy-profiel is al door een ander FPixel-account geclaimd.", NamedTextColor.RED)
            );
          } else {
            String msg = result.error() != null ? result.error().message() : "Koppeling mislukt.";
            player.sendMessage(Component.text("Koppelen mislukt: " + msg, NamedTextColor.RED));
          }
        });
  }
}
