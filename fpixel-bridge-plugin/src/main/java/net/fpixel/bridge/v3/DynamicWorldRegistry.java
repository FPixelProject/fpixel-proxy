package net.fpixel.bridge.v3;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import java.net.InetSocketAddress;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;

/**
 * Manages dynamically registered Velocity backend servers for FPixel v3 cloud worlds
 * and routes/transfers players without restarting Minecraft.
 */
public class DynamicWorldRegistry {
  public static final String SERVER_PREFIX = "world-";

  public record TransferResult(boolean transferred, boolean online, String serverName) {}

  private final ProxyServer server;
  private final Logger logger;
  private final ConcurrentHashMap<UUID, String> pendingByUuid = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<String, String> pendingByName = new ConcurrentHashMap<>();

  public DynamicWorldRegistry(ProxyServer server, Logger logger) {
    this.server = server;
    this.logger = logger;
  }

  public static String serverNameForWorld(String worldId) {
    String clean = worldId.trim().replaceAll("[^a-zA-Z0-9_-]", "-");
    return SERVER_PREFIX + clean;
  }

  public RegisteredServer registerOrUpdateWorld(String worldId, String host, int port) {
    String serverName = serverNameForWorld(worldId);
    InetSocketAddress targetAddr = new InetSocketAddress(host.trim(), port);

    Optional<RegisteredServer> existing = server.getServer(serverName);
    if (existing.isPresent()) {
      InetSocketAddress currentAddr = existing.get().getServerInfo().getAddress();
      boolean sameHostAndPort =
          currentAddr.getHostString().equalsIgnoreCase(targetAddr.getHostString())
              && currentAddr.getPort() == targetAddr.getPort();
      boolean sameResolvedIp =
          !currentAddr.isUnresolved()
              && !targetAddr.isUnresolved()
              && Objects.equals(currentAddr.getAddress(), targetAddr.getAddress());
      if (sameHostAndPort && sameResolvedIp) {
        return existing.get();
      }
      server.unregisterServer(existing.get().getServerInfo());
      ServerInfo updatedInfo = new ServerInfo(serverName, targetAddr);
      RegisteredServer updated = server.registerServer(updatedInfo);
      logger.info(
          "Updated dynamic world server {} -> {}:{} (ip={})",
          serverName,
          host,
          port,
          targetAddr.getAddress() != null ? targetAddr.getAddress().getHostAddress() : "unresolved"
      );
      return updated;
    }

    ServerInfo info = new ServerInfo(serverName, targetAddr);
    RegisteredServer registered = server.registerServer(info);
    logger.info(
        "Registered dynamic world server {} -> {}:{} (ip={})",
        serverName,
        host,
        port,
        targetAddr.getAddress() != null ? targetAddr.getAddress().getHostAddress() : "unresolved"
    );
    return registered;
  }

  public TransferResult transferOrQueue(
      UUID fpixelUuid,
      String username,
      String worldId,
      String host,
      int port
  ) {
    RegisteredServer registered = registerOrUpdateWorld(worldId, host, port);
    String serverName = registered.getServerInfo().getName();

    if (fpixelUuid != null) {
      pendingByUuid.put(fpixelUuid, serverName);
    }
    if (username != null && !username.isBlank()) {
      pendingByName.put(username.trim().toLowerCase(), serverName);
    }

    Optional<Player> onlinePlayer = Optional.empty();
    if (fpixelUuid != null) {
      onlinePlayer = server.getPlayer(fpixelUuid);
    }
    if (onlinePlayer.isEmpty() && username != null && !username.isBlank()) {
      onlinePlayer = server.getPlayer(username.trim());
    }

    if (onlinePlayer.isPresent()) {
      Player player = onlinePlayer.get();
      player.createConnectionRequest(registered).fireAndForget();
      logger.info("Transferred online player {} -> {}", player.getUsername(), serverName);
      return new TransferResult(true, true, serverName);
    }

    return new TransferResult(false, false, serverName);
  }

  public Optional<RegisteredServer> resolveInitialServer(UUID uuid, String username) {
    if (uuid != null) {
      String target = pendingByUuid.get(uuid);
      if (target != null) {
        Optional<RegisteredServer> found = server.getServer(target);
        if (found.isPresent()) {
          return found;
        }
      }
    }
    if (username != null && !username.isBlank()) {
      String target = pendingByName.get(username.trim().toLowerCase());
      if (target != null) {
        Optional<RegisteredServer> found = server.getServer(target);
        if (found.isPresent()) {
          return found;
        }
      }
    }
    return listWorldServers().stream().findFirst();
  }

  public Collection<RegisteredServer> listWorldServers() {
    return server.getAllServers().stream()
        .filter(s -> s.getServerInfo().getName().startsWith(SERVER_PREFIX))
        .toList();
  }
}
