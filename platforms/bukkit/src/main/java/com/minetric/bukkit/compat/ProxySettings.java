package com.minetric.bukkit.compat;

import org.bukkit.Bukkit;

import java.lang.reflect.Method;

/**
 * Whether the server forwards players from a proxy. Read through reflection: spigot.yml's switch has an API that
 * Paper marks for removal, and Velocity's lives in Paper's own classes, not its API.
 */
public final class ProxySettings {

    private ProxySettings() {
    }

    /** spigot.yml's settings.bungeecord: through the API, else Spigot's own field */
    public static boolean bungeeCord() {
        try {
            Object spigot = Bukkit.getServer().getClass().getMethod("spigot").invoke(Bukkit.getServer());
            Method getConfig = spigot.getClass().getMethod("getConfig");
            getConfig.setAccessible(true);
            Object config = getConfig.invoke(spigot);
            return (Boolean) config.getClass().getMethod("getBoolean", String.class).invoke(config, "settings.bungeecord");
        }
        catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            try {
                return Class.forName("org.spigotmc.SpigotConfig").getField("bungee").getBoolean(null);
            }
            catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                return false;
            }
        }
    }

    /** Velocity's modern forwarding, in Paper's global config */
    public static boolean velocity() {
        try {
            Object global = Class.forName("io.papermc.paper.configuration.GlobalConfiguration").getMethod("get").invoke(null);
            Object proxies = global.getClass().getField("proxies").get(global);
            Object velocity = proxies.getClass().getField("velocity").get(proxies);
            return Boolean.TRUE.equals(velocity.getClass().getField("enabled").get(velocity));
        }
        catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return false;
        }
    }
}
