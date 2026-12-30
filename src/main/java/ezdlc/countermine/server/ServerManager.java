package ezdlc.countermine.server;

import ezdlc.IMinecraft;
import ezdlc.countermine.server.impl.BigCraftServer;
import ezdlc.countermine.server.impl.CherryPizzaServer;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ServerManager implements IMinecraft {
    @Getter
    private final List<CMServer> servers = new ArrayList<>();
    private final CMServer fallbackServer;
    private CMServer currentServer;
    private String lastAddress;

    public ServerManager() {
        this.fallbackServer = new CherryPizzaServer();
        this.servers.add(fallbackServer);
        this.servers.add(new BigCraftServer());
        this.currentServer = fallbackServer;
    }

    public void registerServer(CMServer server) {
        servers.add(server);
    }

    public CMServer getActiveServer() {
        String address = getCurrentServerAddress();

        if (address != null && !address.equals(lastAddress)) {
            lastAddress = address;
            currentServer = resolveServer(address);
        } else if (address == null) {
            lastAddress = null;
            currentServer = fallbackServer;
        }

        return currentServer != null ? currentServer : fallbackServer;
    }

    public CMServer resolveServer(String address) {
        if (address == null || address.isEmpty()) {
            return fallbackServer;
        }

        for (CMServer server : servers) {
            if (server.matches(address)) {
                return server;
            }
        }

        return fallbackServer;
    }

    public String getCurrentServerAddress() {
        if (mc.getNetworkHandler() != null && mc.getNetworkHandler().getServerInfo() != null && mc.getNetworkHandler().getServerInfo().address != null) {
            return mc.getNetworkHandler().getServerInfo().address.toLowerCase(Locale.ROOT);
        }
        if (mc.getCurrentServerEntry() != null && mc.getCurrentServerEntry().address != null) {
            return mc.getCurrentServerEntry().address.toLowerCase(Locale.ROOT);
        }
        return null;
    }

    public boolean isCherryPizza() {
        return getActiveServer() instanceof CherryPizzaServer;
    }

    public boolean isBigCraft() {
        return getActiveServer() instanceof BigCraftServer;
    }

    public boolean isSupportedServer() {
        String address = getCurrentServerAddress();
        if (address == null) return false;
        for (CMServer server : servers) {
            if (server.matches(address)) return true;
        }
        return false;
    }
}
