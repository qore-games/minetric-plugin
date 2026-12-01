package com.minetric.bukkit;

import com.minetric.bukkit.compat.BukkitCompat;
import com.minetric.core.platform.OnlinePlayer;
import com.minetric.core.platform.Platform;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.platform.Scheduler;
import com.minetric.core.util.ServerVersion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.logging.Level;

/**
 * The core's view of a Bukkit server. Online players are kept here as they join and leave, so the core's thread
 * reads them without touching Bukkit's own lists (not thread-safe, and regionized on Folia).
 */
final class BukkitPlatform implements Platform {

    private final JavaPlugin plugin;
    private final BukkitCompat compat;
    private final Scheduler scheduler;
    private final Map<UUID, BukkitPlayer> online = new ConcurrentHashMap<>();
    private final PlatformLog log;
    /** PlaceholderAPI's {@code setPlaceholders}, while the server has it */
    private volatile BiFunction<OfflinePlayer, String, String> placeholders;

    BukkitPlatform(JavaPlugin plugin, BukkitCompat compat) {
        this.plugin = plugin;
        this.compat = compat;
        this.scheduler = compat.scheduler(plugin);
        this.log = new PlatformLog() {
            @Override
            public void info(String message) {
                plugin.getLogger().info(message);
            }

            @Override
            public void warn(String message) {
                plugin.getLogger().warning(message);
            }

            @Override
            public void error(String message, Throwable error) {
                plugin.getLogger().log(Level.SEVERE, message, error);
            }
        };
    }

    BukkitPlayer joined(Player player) {
        BukkitPlayer wrapped = new BukkitPlayer(player, compat);
        online.put(player.getUniqueId(), wrapped);
        return wrapped;
    }

    void left(UUID player) {
        online.remove(player);
    }

    void placeholders(BiFunction<OfflinePlayer, String, String> fill) {
        this.placeholders = fill;
    }

    @Override
    public String kind() {
        return "bukkit";
    }

    @Override
    public String serverVersion() {
        ServerVersion version = ServerVersion.parse(Bukkit.getBukkitVersion());
        return Bukkit.getName() + " " + (version == null ? Bukkit.getBukkitVersion() : version) + " (" + compat.name() + ")";
    }

    @Override
    public boolean isProxy() {
        return false;
    }

    @Override
    public boolean behindProxy() {
        return compat.behindProxy();
    }

    @Override
    public boolean onlineMode() {
        return Bukkit.getOnlineMode();
    }

    @Override
    public Path dataFolder() {
        return plugin.getDataFolder().toPath();
    }

    @Override
    public PlatformLog log() {
        return log;
    }

    @Override
    public Scheduler scheduler() {
        return scheduler;
    }

    @Override
    public void runConsoleCommand(String command) {
        scheduler.sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
    }

    /** One task, so they run in order; PlaceholderAPI's values read there, on the main thread (Folia: the global one). */
    @Override
    public void runConsoleCommands(List<String> commands, UUID player) {
        BiFunction<OfflinePlayer, String, String> fill = placeholders;
        scheduler.sync(() -> {
            OfflinePlayer target = fill == null ? null : Bukkit.getOfflinePlayer(player);
            for (String command : commands) {
                String line = command;
                if (fill != null && line.indexOf('%') >= 0) {
                    try {
                        line = fill.apply(target, line);
                    }
                    catch (RuntimeException | LinkageError error) {
                        log.warn("PlaceholderAPI failed on \"" + command + "\" (" + error + "): run as written.");
                    }
                }
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
            }
        });
    }

    @Override
    public OnlinePlayer player(UUID id) {
        return online.get(id);
    }

    @Override
    public OnlinePlayer player(String name) {
        for (BukkitPlayer player : online.values()) if (player.name().toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) return player;
        return null;
    }

    @Override
    public Collection<? extends OnlinePlayer> players() {
        return online.values();
    }

    @Override
    public InputStream resource(String path) {
        return plugin.getResource(path);
    }
}
