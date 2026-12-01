package com.minetric.bukkit.compat;

import com.minetric.core.platform.Scheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Plain Spigot (and CraftBukkit), which lacks Paper's additions: the address a player typed comes from the login
 * event, work goes through the Bukkit scheduler, the client's brand is unknown.
 */
public final class SpigotCompat implements BukkitCompat {

    private final Map<UUID, String> hosts = new ConcurrentHashMap<>();

    @Override
    public String name() {
        return "spigot";
    }

    @Override
    public Scheduler scheduler(Plugin plugin) {
        return new Scheduler() {
            @Override
            public void sync(Runnable task) {
                if (Bukkit.isPrimaryThread()) task.run();
                else Bukkit.getScheduler().runTask(plugin, task);
            }

            @Override
            public void forPlayer(UUID player, long delayMillis, Runnable task) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (Bukkit.getPlayer(player) != null) task.run();
                }, Math.max(1, delayMillis / 50));
            }
        };
    }

    @Override
    public void registerListeners(Plugin plugin, Consumer<UUID> activity) {
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.MONITOR)
            public void onLogin(PlayerLoginEvent event) {
                if (event.getResult() == PlayerLoginEvent.Result.ALLOWED) hosts.put(event.getPlayer().getUniqueId(), event.getHostname());
            }

            @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
            public void onChat(AsyncPlayerChatEvent event) {
                activity.accept(event.getPlayer().getUniqueId());
            }

            @EventHandler(priority = EventPriority.MONITOR)
            public void onQuit(PlayerQuitEvent event) {
                hosts.remove(event.getPlayer().getUniqueId());
            }
        }, plugin);
    }

    @Override
    public String host(Player player) {
        return hosts.remove(player.getUniqueId());
    }

    @Override
    public String locale(Player player) {
        return player.getLocale();
    }

    @Override
    public String clientBrand(Player player) {
        return null;
    }

    @Override
    public boolean behindProxy() {
        return ProxySettings.bungeeCord();
    }
}
