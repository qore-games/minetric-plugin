package com.minetric.bungee;

import com.minetric.core.MinetricCore;
import com.minetric.core.platform.CommandSource;
import com.minetric.core.platform.JoinInfo;
import com.minetric.core.platform.OnlinePlayer;
import com.minetric.core.platform.Platform;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.platform.Scheduler;
import com.minetric.core.proxy.BridgeMessage;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.connection.PendingConnection;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.event.PostLoginEvent;
import net.md_5.bungee.api.event.ServerConnectedEvent;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.plugin.TabExecutor;
import net.md_5.bungee.event.EventHandler;
import net.md_5.bungee.event.EventPriority;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Minetric on BungeeCord and Waterfall: a player's join with the address they typed, their real IP and whether the
 * proxy authenticated them; sessions per Minetric server on backends that don't run Minetric; {@code /minetric}.
 */
public final class MinetricBungeePlugin extends Plugin implements Listener, Platform {

    private MinetricCore core;
    private PlatformLog log;

    @Override
    public void onEnable() {
        log = new PlatformLog() {
            @Override
            public void info(String message) {
                getLogger().info(message);
            }

            @Override
            public void warn(String message) {
                getLogger().warning(message);
            }

            @Override
            public void error(String message, Throwable error) {
                getLogger().log(Level.SEVERE, message, error);
            }
        };
        core = new MinetricCore(this, getDescription().getVersion());
        try {
            core.enable();
        }
        catch (Exception error) {
            log.error("Minetric could not start: " + error.getMessage(), error);
            core = null;
            return;
        }
        getProxy().registerChannel(BridgeMessage.CHANNEL);
        getProxy().getPluginManager().registerListener(this, this);
        getProxy().getPluginManager().registerCommand(this, new MinetricBungeeCommand());
        // A reload with players online: they are known again, their sessions start now
        for (ProxiedPlayer player : getProxy().getPlayers()) {
            core.proxyLogin(player.getUniqueId(), player.getName(), new JoinInfo(null, null, null, null));
            if (player.getServer() != null) core.proxyConnected(player.getUniqueId(), player.getServer().getInfo().getName());
        }
    }

    @Override
    public void onDisable() {
        if (core != null) core.disable();
        core = null;
    }

    // ---- events ----------------------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPostLogin(PostLoginEvent event) {
        ProxiedPlayer player = event.getPlayer();
        PendingConnection connection = player.getPendingConnection();
        InetSocketAddress host = connection.getVirtualHost();
        core.proxyLogin(player.getUniqueId(), player.getName(), new JoinInfo(host == null ? null : host.getHostString(), ip(connection.getSocketAddress()),
            connection.isOnlineMode(), null));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onServerConnected(ServerConnectedEvent event) {
        core.proxyConnected(event.getPlayer().getUniqueId(), event.getServer().getInfo().getName());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDisconnect(PlayerDisconnectEvent event) {
        core.proxyDisconnected(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPluginMessage(PluginMessageEvent event) {
        if (!BridgeMessage.CHANNEL.equals(event.getTag())) return;
        // Between Minetric's own: never forwarded to a client, and a client can't fake it
        event.setCancelled(true);
        if (event.getSender() instanceof Server) core.bridgeMessage(((Server) event.getSender()).getInfo().getName(), event.getData());
    }

    private static String ip(SocketAddress address) {
        return address instanceof InetSocketAddress && ((InetSocketAddress) address).getAddress() != null
            ? ((InetSocketAddress) address).getAddress().getHostAddress() : null;
    }

    // ---- the command -----------------------------------------------------------------------------------------------

    private final class MinetricBungeeCommand extends Command implements TabExecutor {

        MinetricBungeeCommand() {
            super("minetric", null, "mtr");
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            if (core != null) core.command().execute(source(sender), args);
        }

        @Override
        public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
            return core == null ? new ArrayList<String>() : core.command().complete(source(sender), args);
        }
    }

    private static CommandSource source(CommandSender sender) {
        return new CommandSource() {
            @Override
            public boolean isConsole() {
                return !(sender instanceof ProxiedPlayer);
            }

            @Override
            public boolean hasPermission(String permission) {
                return sender.hasPermission(permission);
            }

            @Override
            public void reply(Tone tone, String text) {
                ChatColor colour = tone == Tone.SUCCESS ? ChatColor.GREEN : tone == Tone.ERROR ? ChatColor.RED : tone == Tone.MUTED ? ChatColor.GRAY : ChatColor.WHITE;
                TextComponent message = new TextComponent("[Minetric] ");
                message.setColor(ChatColor.GOLD);
                TextComponent body = new TextComponent(text);
                body.setColor(colour);
                message.addExtra(body);
                sender.sendMessage(message);
            }

            @Override
            public UUID playerId() {
                return sender instanceof ProxiedPlayer ? ((ProxiedPlayer) sender).getUniqueId() : null;
            }
        };
    }

    // ---- the platform ----------------------------------------------------------------------------------------------

    @Override
    public String kind() {
        return "bungee";
    }

    @Override
    public String serverVersion() {
        // "git:BungeeCord-Proxy:26.1-R0.1-SNAPSHOT:c7c37f6:2115" → "26.1", "build 2115"
        java.util.regex.Matcher version = java.util.regex.Pattern.compile("(\\d+\\.\\d+(?:\\.\\d+)?)-R[^:]*(?::[^:]*:(\\d+))?").matcher(getProxy().getVersion());
        if (!version.find()) return getProxy().getName() + " " + getProxy().getVersion();
        return getProxy().getName() + " " + version.group(1) + (version.group(2) == null ? "" : " (build " + version.group(2) + ")");
    }

    @Override
    public boolean isProxy() {
        return true;
    }

    @Override
    public boolean behindProxy() {
        return false;
    }

    @Override
    public boolean onlineMode() {
        return getProxy().getConfig().isOnlineMode();
    }

    @Override
    public Path dataFolder() {
        return getDataFolder().toPath();
    }

    @Override
    public PlatformLog log() {
        return log;
    }

    @Override
    public Scheduler scheduler() {
        return new Scheduler() {
            @Override
            public void sync(Runnable task) {
                task.run();
            }

            @Override
            public void forPlayer(UUID player, long delayMillis, Runnable task) {
                getProxy().getScheduler().schedule(MinetricBungeePlugin.this, () -> {
                    if (getProxy().getPlayer(player) != null) task.run();
                }, delayMillis, TimeUnit.MILLISECONDS);
            }
        };
    }

    @Override
    public void runConsoleCommand(String command) {
        getProxy().getPluginManager().dispatchCommand(getProxy().getConsole(), command);
    }

    @Override
    public OnlinePlayer player(UUID id) {
        ProxiedPlayer player = getProxy().getPlayer(id);
        return player == null ? null : wrap(player);
    }

    @Override
    public OnlinePlayer player(String name) {
        ProxiedPlayer player = getProxy().getPlayer(name);
        return player == null ? null : wrap(player);
    }

    @Override
    public Collection<? extends OnlinePlayer> players() {
        List<OnlinePlayer> out = new ArrayList<>();
        for (ProxiedPlayer player : getProxy().getPlayers()) out.add(wrap(player));
        return out;
    }

    @Override
    public InputStream resource(String path) {
        return getResourceAsStream(path);
    }

    private static OnlinePlayer wrap(ProxiedPlayer player) {
        return new OnlinePlayer() {
            @Override
            public UUID id() {
                return player.getUniqueId();
            }

            @Override
            public String name() {
                return player.getName();
            }

            @Override
            public String locale() {
                Locale locale = player.getLocale();
                return locale == null ? null : locale.toString().toLowerCase(Locale.ROOT);
            }

            @Override
            public void sendMessage(String text) {
                player.sendMessage(new TextComponent(text));
            }

            @Override
            public String server() {
                return player.getServer() == null ? null : player.getServer().getInfo().getName();
            }
        };
    }
}
