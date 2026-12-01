package com.minetric.core.platform;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * What the core asks of a platform (Bukkit, BungeeCord, Velocity): everything it needs to run there, and nothing of
 * the platform's own types. Each platform module implements it once; a version adapter inside it (Folia's
 * schedulers, Paper's events) stays behind it.
 */
public interface Platform {

    /** {@code bukkit}, {@code bungee} or {@code velocity}. */
    String kind();

    /** The server software and its version, for logs and the API's User-Agent ({@code Paper 26.3}). */
    String serverVersion();

    /** Whether it is a proxy (BungeeCord, Velocity): it sees joins and server switches, not gameplay. */
    boolean isProxy();

    /** Whether this game server sits behind a proxy that forwards players (BungeeCord or Velocity forwarding). */
    boolean behindProxy();

    /** Whether the server authenticates players with Mojang itself (its online mode). */
    boolean onlineMode();

    /** The plugin's folder ({@code plugins/Minetric}). */
    Path dataFolder();

    PlatformLog log();

    Scheduler scheduler();

    /** Runs a command as the console, on the thread the platform wants for it. */
    void runConsoleCommand(String command);

    /**
     * Runs commands about a player as the console, in order: a platform with a placeholder plugin (PlaceholderAPI on
     * Bukkit) fills in that player's {@code %…%} values first, whether they are still online or not.
     */
    default void runConsoleCommands(List<String> commands, UUID player) {
        for (String command : commands) runConsoleCommand(command);
    }

    /** An online player by id, or null. */
    OnlinePlayer player(UUID id);

    /** An online player by exact name (case-insensitive), or null. */
    OnlinePlayer player(String name);

    Collection<? extends OnlinePlayer> players();

    /** A file bundled in the plugin's jar (the config template), or null. */
    InputStream resource(String path);
}
