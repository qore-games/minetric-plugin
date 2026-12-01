package com.minetric.bukkit;

import com.minetric.bukkit.compat.BukkitCompat;
import com.minetric.bukkit.compat.CompatLoader;
import com.minetric.bukkit.papi.PlaceholderHook;
import com.minetric.core.MinetricCore;
import com.minetric.core.platform.JoinInfo;
import com.minetric.core.proxy.BridgeMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.InetSocketAddress;
import java.util.logging.Level;

/**
 * Minetric on Spigot, Paper, Purpur and Folia, 1.21 to 26.x (docs/compatibility.md). Joins (on a server on its own),
 * sessions with active time, welcome gifts, {@code /minetric}, PlaceholderAPI's {@code %minetric_…%} when the server
 * has it; behind a proxy, it tells the proxy it counts its own sessions ({@link BridgeMessage}).
 */
public final class MinetricBukkitPlugin extends JavaPlugin implements Listener {

    private MinetricCore core;
    private BukkitPlatform platform;
    private BukkitCompat compat;
    private PlaceholderHook placeholders;

    @Override
    public void onEnable() {
        try {
            compat = CompatLoader.load();
        }
        catch (IllegalStateException error) {
            getLogger().severe(error.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        platform = new BukkitPlatform(this, compat);
        core = new MinetricCore(platform, getDescription().getVersion());
        try {
            core.enable();
        }
        catch (Exception error) {
            getLogger().log(Level.SEVERE, "Minetric could not start: " + error.getMessage(), error);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getMessenger().registerOutgoingPluginChannel(this, BridgeMessage.CHANNEL);
        getServer().getPluginManager().registerEvents(this, this);
        compat.registerListeners(this, core::activity);
        PluginCommand command = getCommand("minetric");
        if (command != null) {
            BukkitCommand executor = new BukkitCommand(core.command());
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            placeholders = PlaceholderHook.register(this, core.placeholders());
            // Gift commands take its placeholders even when our expansion couldn't register
            if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) platform.placeholders(PlaceholderHook::fill);
            if (placeholders != null) getLogger().info("PlaceholderAPI: %minetric_...% placeholders are ready, and they work in gifts.commands.");
        }
        // A reload with players online: their sessions start now (their join was before)
        for (Player player : Bukkit.getOnlinePlayers()) core.playerJoined(platform.joined(player), new JoinInfo(compat.host(player), null, null, null));
    }

    @Override
    public void onDisable() {
        if (platform != null) platform.placeholders(null);
        if (placeholders != null) placeholders.unregister();
        placeholders = null;
        if (core != null) core.disable();
        core = null;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        BukkitPlayer wrapped = platform.joined(player);
        InetSocketAddress address = player.getAddress();
        String host = compat.host(player);
        JoinInfo info = new JoinInfo(host, address == null || address.getAddress() == null ? null : address.getAddress().getHostAddress(),
            Bukkit.getOnlineMode(), compat.clientBrand(player));
        core.playerJoined(wrapped, info);
        if (core.sendsBridgeHello()) {
            byte[] hello = core.bridgeHello();
            // A second in: the connection is in play, the proxy's plugin ready to hear it
            platform.scheduler().forPlayer(player.getUniqueId(), 1000, () -> player.sendPluginMessage(this, BridgeMessage.CHANNEL, hello));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        core.playerQuit(event.getPlayer().getUniqueId());
        platform.left(event.getPlayer().getUniqueId());
    }

    /** Moving or looking around: active. Called on every movement packet, so it does as little as possible */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getZ() != to.getZ() || from.getYaw() != to.getYaw() || from.getPitch() != to.getPitch()) {
            core.activity(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        core.activity(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        core.activity(event.getPlayer().getUniqueId());
    }
}
