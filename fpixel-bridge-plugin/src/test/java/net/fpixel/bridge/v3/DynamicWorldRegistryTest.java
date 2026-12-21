package net.fpixel.bridge.v3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class DynamicWorldRegistryTest {

  @Test
  void reRegistersServerWhenResolvedIpChangesOrIsUnresolved() throws Exception {
    Map<String, RegisteredServer> servers = new ConcurrentHashMap<>();
    AtomicInteger registerCount = new AtomicInteger();
    AtomicInteger unregisterCount = new AtomicInteger();

    ProxyServer proxy =
        (ProxyServer)
            Proxy.newProxyInstance(
                ProxyServer.class.getClassLoader(),
                new Class<?>[] {ProxyServer.class},
                (obj, method, args) -> {
                  String name = method.getName();
                  if ("getServer".equals(name)) {
                    return Optional.ofNullable(servers.get((String) args[0]));
                  }
                  if ("registerServer".equals(name)) {
                    ServerInfo info = (ServerInfo) args[0];
                    registerCount.incrementAndGet();
                    RegisteredServer rs =
                        (RegisteredServer)
                            Proxy.newProxyInstance(
                                RegisteredServer.class.getClassLoader(),
                                new Class<?>[] {RegisteredServer.class},
                                (rObj, rMethod, rArgs) -> {
                                  if ("getServerInfo".equals(rMethod.getName())) {
                                    return info;
                                  }
                                  return null;
                                });
                    servers.put(info.getName(), rs);
                    return rs;
                  }
                  if ("unregisterServer".equals(name)) {
                    ServerInfo info = (ServerInfo) args[0];
                    unregisterCount.incrementAndGet();
                    servers.remove(info.getName());
                    return null;
                  }
                  if ("getAllServers".equals(name)) {
                    return servers.values();
                  }
                  return null;
                });

    DynamicWorldRegistry registry =
        new DynamicWorldRegistry(proxy, LoggerFactory.getLogger(DynamicWorldRegistryTest.class));

    String worldId = "22222222-2222-4222-8222-222222222201";
    String serverName = DynamicWorldRegistry.serverNameForWorld(worldId);

    // Pre-seed stale resolved IP (172.21.0.7) for host "127.0.0.1"
    InetSocketAddress staleAddr =
        new InetSocketAddress(InetAddress.getByAddress("127.0.0.1", new byte[] {127, 0, 0, 2}), 25565);
    proxy.registerServer(new ServerInfo(serverName, staleAddr));
    assertEquals(1, registerCount.get());
    assertEquals(0, unregisterCount.get());

    // Calling registerOrUpdateWorld with same hostname "127.0.0.1" resolves to 127.0.0.1 != 127.0.0.2
    // so it must unregister the stale ServerInfo and register the fresh one.
    RegisteredServer updated = registry.registerOrUpdateWorld(worldId, "127.0.0.1", 25565);
    assertEquals(2, registerCount.get());
    assertEquals(1, unregisterCount.get());
    assertEquals("127.0.0.1", updated.getServerInfo().getAddress().getAddress().getHostAddress());

    // Repeating with the exact same resolved IP reuses the existing registration.
    RegisteredServer reused = registry.registerOrUpdateWorld(worldId, "127.0.0.1", 25565);
    assertSame(updated, reused);
    assertEquals(2, registerCount.get());
    assertEquals(1, unregisterCount.get());
  }
}
