package com.minetric.velocity;

import com.google.inject.Inject;
import com.minetric.core.MinetricCore;
import com.minetric.core.platform.CommandSource;
import com.minetric.core.platform.JoinInfo;
import com.minetric.core.platform.OnlinePlayer;
import com.minetric.core.platform.Platform;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.platform.Scheduler;
import com.minetric.core.proxy.BridgeMessage;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Minetric on Velocity 3.x and 4.x: a player's join with the address they typed, their real IP and whether the proxy
 * authenticated them; sessions per Minetric server on backends that don't run Minetric; {@code /minetric}.
 */
public final class MinetricVelocityPlugin implements Platform {

    private static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(BridgeMessage.CHANNEL);

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;
    private final PlatformLog log;
    private MinetricCore core;

    @Inject
    public MinetricVelocityPlugin(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
        this.log = new PlatformLog() {
            @Override
            public void info(String message) {
                logger.info(message);
            }

            @Override
            public void warn(String message) {
                logger.warn(message);
            }

            @Override
            public void error(String message, Throwable error) {
                logger.error(message, error);
            }
        };
    }

    @Subscribe
    public void onInitialize(ProxyInitializeEvent event) {
        core = new MinetricCore(this, version());
        try {
            core.enable();
        }
        catch (Exception error) {
            log.error("Minetric could not start: " + error.getMessage(), error);
            core = null;
            return;
        }
        server.getChannelRegistrar().register(CHANNEL);
        server.getCommandManager().register(server.getCommandManager().metaBuilder("minetric").aliases("mtr").plugin(this).build(), new MinetricVelocityCommand());
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent event) {
        if (core != null) core.disable();
        core = null;
    }

    @Subscribe
    public void onPostLogin(PostLoginEvent event) {
        if (core == null) return;
        Player player = event.getPlayer();
        InetSocketAddress remote = player.getRemoteAddress();
        String host = player.getVirtualHost().map(InetSocketAddress::getHostString).orElse(null);
        core.proxyLogin(player.getUniqueId(), player.getUsername(), new JoinInfo(host,
            remote == null || remote.getAddress() == null ? null : remote.getAddress().getHostAddress(), player.isOnlineMode(), player.getClientBrand()));
    }

    @Subscribe
    public void onServerConnected(ServerConnectedEvent event) {
        if (core != null) core.proxyConnected(event.getPlayer().getUniqueId(), event.getServer().getServerInfo().getName());
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        if (core != null) core.proxyDisconnected(event.getPlayer().getUniqueId());
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().getId().equals(BridgeMessage.CHANNEL)) return;
        // Between Minetric's own: never forwarded to a client, and a client can't fake it
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (core != null && event.getSource() instanceof ServerConnection) {
            core.bridgeMessage(((ServerConnection) event.getSource()).getServerInfo().getName(), event.getData());
        }
    }

    private String version() {
        return server.getPluginManager().fromInstance(this).flatMap(container -> container.getDescription().getVersion()).orElse("unknown");
    }

    // ---- the command -----------------------------------------------------------------------------------------------

    private final class MinetricVelocityCommand implements SimpleCommand {

        @Override
        public void execute(Invocation invocation) {
            if (core != null) core.command().execute(source(invocation.source()), invocation.arguments());
        }

        @Override
        public List<String> suggest(Invocation invocation) {
            return core == null ? new ArrayList<String>() : core.command().complete(source(invocation.source()), invocation.arguments());
        }
    }

    private static CommandSource source(com.velocitypowered.api.command.CommandSource sender) {
        return new CommandSource() {
            @Override
            public boolean isConsole() {
                return !(sender instanceof Player);
            }

            @Override
            public boolean hasPermission(String permission) {
                return sender.hasPermission(permission);
            }

            @Override
            public void reply(Tone tone, String text) {
                NamedTextColor colour = tone == Tone.SUCCESS ? NamedTextColor.GREEN : tone == Tone.ERROR ? NamedTextColor.RED : tone == Tone.MUTED ? NamedTextColor.GRAY : NamedTextColor.WHITE;
                sender.sendMessage(Component.text("[Minetric] ", NamedTextColor.GOLD).append(Component.text(text, colour)));
            }

            @Override
            public UUID playerId() {
                return sender instanceof Player ? ((Player) sender).getUniqueId() : null;
            }
        };
    }

    // ---- the platform ----------------------------------------------------------------------------------------------

    @Override
    public String kind() {
        return "velocity";
    }

    @Override
    public String serverVersion() {
        return server.getVersion().getName() + " " + server.getVersion().getVersion();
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
        return server.getConfiguration().isOnlineMode();
    }

    @Override
    public Path dataFolder() {
        return dataDirectory;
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
                server.getScheduler().buildTask(MinetricVelocityPlugin.this, () -> {
                    if (server.getPlayer(player).isPresent()) task.run();
                }).delay(delayMillis, TimeUnit.MILLISECONDS).schedule();
            }
        };
    }

    @Override
    public void runConsoleCommand(String command) {
        server.getCommandManager().executeAsync(server.getConsoleCommandSource(), command);
    }

    @Override
    public OnlinePlayer player(UUID id) {
        return server.getPlayer(id).map(MinetricVelocityPlugin::wrap).orElse(null);
    }

    @Override
    public OnlinePlayer player(String name) {
        return server.getPlayer(name).map(MinetricVelocityPlugin::wrap).orElse(null);
    }

    @Override
    public Collection<? extends OnlinePlayer> players() {
        List<OnlinePlayer> out = new ArrayList<>();
        for (Player player : server.getAllPlayers()) out.add(wrap(player));
        return out;
    }

    @Override
    public InputStream resource(String path) {
        return MinetricVelocityPlugin.class.getClassLoader().getResourceAsStream(path);
    }

    private static OnlinePlayer wrap(Player player) {
        return new OnlinePlayer() {
            @Override
            public UUID id() {
                return player.getUniqueId();
            }

            @Override
            public String name() {
                return player.getUsername();
            }

            @Override
            public String locale() {
                Locale locale = player.getEffectiveLocale();
                return locale == null ? null : locale.toString().toLowerCase(Locale.ROOT);
            }

            @Override
            public void sendMessage(String text) {
                player.sendMessage(Component.text(text));
            }

            @Override
            public String server() {
                Optional<ServerConnection> current = player.getCurrentServer();
                return current.map(connection -> connection.getServerInfo().getName()).orElse(null);
            }
        };
    }
}
