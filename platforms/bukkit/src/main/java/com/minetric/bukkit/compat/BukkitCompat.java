package com.minetric.bukkit.compat;

import com.minetric.core.platform.Scheduler;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * What differs between the Bukkit servers Minetric runs on, behind one interface (docs/architecture.md "Version
 * adapters"): {@link SpigotCompat} for plain Spigot, {@code paper.PaperCompat} for Paper, Purpur and Folia.
 * {@link CompatLoader} picks one at start.
 */
public interface BukkitCompat {

    /** For the logs: {@code spigot}, {@code paper}, {@code folia}. */
    String name();

    Scheduler scheduler(Plugin plugin);

    /** Registers the version's own events: chat (activity), the login's host. */
    void registerListeners(Plugin plugin, Consumer<UUID> activity);

    /** The address the player typed to join (raw: Minetric normalizes it), or null. */
    String host(Player player);

    /** The client's language ({@code en_us}), or null. */
    String locale(Player player);

    /** The client's brand ({@code vanilla}, {@code fabric}), or null when the version can't tell. */
    String clientBrand(Player player);

    /** Whether the server sits behind BungeeCord or Velocity (its forwarding is on). */
    boolean behindProxy();
}
