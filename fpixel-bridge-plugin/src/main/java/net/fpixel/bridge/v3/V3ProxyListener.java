package net.fpixel.bridge.v3;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.player.GameProfileRequestEvent;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.util.GameProfile;
import java.util.Optional;
import net.fpixel.bridge.api.PlatformApiClient;
import net.fpixel.bridge.api.PlatformApiClient.YggdrasilProfileResult;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;

/**
 * Velocity v3 listener:
 * 1. Injects the player's canonical fpixel_uuid and RSA-signed Yggdrasil textures
 *    property into the GameProfile forwarded to Paper 26.3 backends.
 * 2. Routes incoming players directly to their queued dynamic cloud world.
 */
public class V3ProxyListener {
  private final PlatformApiClient apiClient;
  private final DynamicWorldRegistry worldRegistry;
  private final Logger logger;

  public V3ProxyListener(
      PlatformApiClient apiClient,
      DynamicWorldRegistry worldRegistry,
      Logger logger
  ) {
    this.apiClient = apiClient;
    this.worldRegistry = worldRegistry;
    this.logger = logger;
  }

  @Subscribe
  public void onGameProfileRequest(GameProfileRequestEvent event) {
    String username = event.getUsername();
    try {
      Optional<YggdrasilProfileResult> profileOpt = apiClient.fetchYggdrasilProfileByUsername(username);
      if (profileOpt.isPresent()) {
        YggdrasilProfileResult res = profileOpt.get();
        event.setGameProfile(new GameProfile(res.uuid(), res.name(), res.properties()));
        logger.debug(
            "Applied FPixel v3 GameProfile for {} (uuid={}, props={})",
            res.name(),
            res.uuid(),
            res.properties().size()
        );
      } else {
        logger.debug("No FPixel v3 Yggdrasil profile found for {}; keeping Velocity default", username);
      }
    } catch (Exception ex) {
      logger.warn("Failed fetching Yggdrasil profile for {}: {}", username, ex.getMessage());
    }
  }

  @Subscribe
  public void onChooseInitialServer(PlayerChooseInitialServerEvent event) {
    Player player = event.getPlayer();
    Optional<RegisteredServer> target =
        worldRegistry.resolveInitialServer(player.getUniqueId(), player.getUsername());
    if (target.isPresent()) {
      event.setInitialServer(target.get());
      logger.info(
          "Routing {} ({}) to initial server {}",
          player.getUsername(),
          player.getUniqueId(),
          target.get().getServerInfo().getName()
      );
    } else {
      event.setInitialServer(null);
      player.disconnect(
          Component.text(
              "No active FPixel v3 world selected. Start a world from the FPixel Launcher.",
              NamedTextColor.RED
          )
      );
    }
  }

  @Subscribe
  public void onKickedFromServer(KickedFromServerEvent event) {
    Component reason = event.getServerKickReason().orElse(
        Component.text(
            "Unable to connect to your FPixel v3 world. It may still be starting up — please try again.",
            NamedTextColor.RED
        )
    );
    event.setResult(KickedFromServerEvent.DisconnectPlayer.create(reason));
  }
}
