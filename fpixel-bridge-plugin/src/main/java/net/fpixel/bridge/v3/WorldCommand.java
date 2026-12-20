package net.fpixel.bridge.v3;

import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import java.util.Collection;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * In-game /world command allowing players to list or switch between
 * registered FPixel v3 cloud worlds without restarting Minecraft.
 */
public class WorldCommand implements SimpleCommand {
  private final DynamicWorldRegistry worldRegistry;

  public WorldCommand(DynamicWorldRegistry worldRegistry) {
    this.worldRegistry = worldRegistry;
  }

  @Override
  public void execute(Invocation invocation) {
    if (!(invocation.source() instanceof Player player)) {
      invocation.source().sendMessage(Component.text("This command can only be used in-game.", NamedTextColor.RED));
      return;
    }

    Collection<RegisteredServer> worlds = worldRegistry.listWorldServers();
    String[] args = invocation.arguments();

    if (args.length == 0) {
      if (worlds.isEmpty()) {
        player.sendMessage(Component.text("No cloud worlds are currently active.", NamedTextColor.GRAY));
        return;
      }
      String list = worlds.stream()
          .map(s -> s.getServerInfo().getName())
          .sorted()
          .reduce((a, b) -> a + ", " + b)
          .orElse("");
      player.sendMessage(Component.text("Active worlds: " + list, NamedTextColor.AQUA));
      player.sendMessage(Component.text("Use /world <name> to switch immediately.", NamedTextColor.GRAY));
      return;
    }

    String query = args[0].trim().toLowerCase();
    RegisteredServer matched = worlds.stream()
        .filter(s -> {
          String name = s.getServerInfo().getName().toLowerCase();
          return name.equals(query)
              || name.equals(DynamicWorldRegistry.SERVER_PREFIX + query)
              || name.startsWith(query)
              || name.startsWith(DynamicWorldRegistry.SERVER_PREFIX + query);
        })
        .findFirst()
        .orElse(null);

    if (matched == null) {
      player.sendMessage(Component.text("World not found: " + args[0], NamedTextColor.RED));
      return;
    }

    player.sendMessage(Component.text("Switching to " + matched.getServerInfo().getName() + "...", NamedTextColor.AQUA));
    player.createConnectionRequest(matched).fireAndForget();
  }

  @Override
  public List<String> suggest(Invocation invocation) {
    String prefix = invocation.arguments().length > 0 ? invocation.arguments()[0].trim().toLowerCase() : "";
    return worldRegistry.listWorldServers().stream()
        .map(s -> s.getServerInfo().getName())
        .filter(n -> n.toLowerCase().startsWith(prefix))
        .sorted()
        .toList();
  }
}
