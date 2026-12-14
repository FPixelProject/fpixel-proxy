package net.fpixel.bridge;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Dependency;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import java.io.IOException;
import java.nio.file.Path;
import net.fpixel.bridge.api.PlatformApiClient;
import net.fpixel.bridge.command.ClaimCommand;
import net.fpixel.bridge.command.LoginCommand;
import net.fpixel.bridge.command.RegisterCommand;
import net.fpixel.bridge.config.BridgeConfig;
import net.fpixel.bridge.listener.QuarantineListener;
import net.fpixel.bridge.session.SessionManager;
import org.slf4j.Logger;

@Plugin(
    id = "fpixel-bridge",
    name = "FPixel Bridge",
    version = "0.1.0",
    description = "FPixel v3 Velocity authentication, lobby quarantine, and v2 claim bridge",
    authors = {"FPixelProject"},
    dependencies = {
        @Dependency(id = "floodgate", optional = true)
    }
)
public class FPixelBridgePlugin {
  private final ProxyServer server;
  private final Logger logger;
  private final Path dataDirectory;

  @Inject
  public FPixelBridgePlugin(
      ProxyServer server,
      Logger logger,
      @DataDirectory Path dataDirectory
  ) {
    this.server = server;
    this.logger = logger;
    this.dataDirectory = dataDirectory;
  }

  @Subscribe
  public void onProxyInitialize(ProxyInitializeEvent event) {
    BridgeConfig config;
    try {
      config = BridgeConfig.load(dataDirectory);
    } catch (IOException ex) {
      logger.error("Failed to load fpixel-bridge config.toml", ex);
      return;
    }

    PlatformApiClient apiClient = new PlatformApiClient(
        config.apiBaseUrl(),
        config.internalV2ApiKey(),
        config.requestTimeoutMs()
    );
    SessionManager sessionManager = new SessionManager();

    server.getEventManager().register(this, new QuarantineListener(server, config, sessionManager));

    CommandManager commands = server.getCommandManager();
    commands.register(
        commands.metaBuilder("register").plugin(this).build(),
        new RegisterCommand(server, config, apiClient, sessionManager, logger)
    );
    commands.register(
        commands.metaBuilder("login").plugin(this).build(),
        new LoginCommand(server, config, apiClient, sessionManager, logger)
    );
    commands.register(
        commands.metaBuilder("claim").plugin(this).build(),
        new ClaimCommand(apiClient, sessionManager, logger)
    );

    logger.info(
        "fpixel-bridge initialized (api={}, quarantine={}, target={})",
        config.apiBaseUrl(),
        config.quarantineServer(),
        config.targetServer()
    );
  }
}
