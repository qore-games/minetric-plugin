package com.minetric.bukkit.paper;

import com.minetric.bukkit.compat.BukkitCompat;
import com.minetric.bukkit.compat.ProxySettings;
import com.minetric.core.platform.Scheduler;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.net.InetSocketAddress;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Paper, Purpur and Folia (compiled against Paper's API 1.21): Paper's own chat event, the address a player typed
 * ({@code getVirtualHost}) and their client's brand, and the region schedulers, which Folia requires and Paper runs
 * on its main thread. Loaded by {@code CompatLoader} by name, never referenced from {@code main}, so plain Spigot
 * never reads its classes (Paper's types are missing there).
 */
public final class PaperCompat implements BukkitCompat {

    private final boolean folia;

    public PaperCompat(boolean folia) {
        this.folia = folia;
    }

    @Override
    public String name() {
        return folia ? "folia" : "paper";
    }

    @Override
    public Scheduler scheduler(Plugin plugin) {
        return new Scheduler() {
            @Override
            public void sync(Runnable task) {
                Bukkit.getGlobalRegionScheduler().execute(plugin, task);
            }

            @Override
            public void forPlayer(UUID id, long delayMillis, Runnable task) {
                Player player = Bukkit.getPlayer(id);
                if (player == null) return;
                if (delayMillis <= 0) player.getScheduler().run(plugin, scheduled -> task.run(), null);
                // Folia's entity scheduler runs the task where the player is, wherever they moved meanwhile
                else player.getScheduler().runDelayed(plugin, scheduled -> task.run(), null, Math.max(1, delayMillis / 50));
            }
        };
    }

    @Override
    public void registerListeners(Plugin plugin, Consumer<UUID> activity) {
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
            public void onChat(AsyncChatEvent event) {
                activity.accept(event.getPlayer().getUniqueId());
            }
        }, plugin);
    }

    @Override
    public String host(Player player) {
        InetSocketAddress host = player.getVirtualHost();
        return host == null ? null : host.getHostString();
    }

    @Override
    public String locale(Player player) {
        Locale locale = player.locale();
        return locale == null ? null : locale.toString().toLowerCase(Locale.ROOT);
    }

    @Override
    public String clientBrand(Player player) {
        return player.getClientBrandName();
    }

    @Override
    public boolean behindProxy() {
        return ProxySettings.bungeeCord() || ProxySettings.velocity();
    }
}
