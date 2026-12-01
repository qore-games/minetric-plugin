package com.minetric.bukkit.compat;

import com.minetric.core.util.ServerVersion;
import org.bukkit.Bukkit;

/**
 * Picks the version adapter at start: Paper's on Paper, Purpur and Folia (their events, the region schedulers Folia
 * requires), else Spigot's. Refuses a server older than {@link #OLDEST}: Minetric isn't built for it (on an older
 * network, install it on the proxy alone).
 */
public final class CompatLoader {

    /** The oldest Minecraft version Minetric runs on (docs/compatibility.md) */
    public static final ServerVersion OLDEST = new ServerVersion(1, 21, 0);

    private static final String PAPER = "com.minetric.bukkit.paper.PaperCompat";

    private CompatLoader() {
    }

    public static BukkitCompat load() {
        ServerVersion version = ServerVersion.parse(Bukkit.getBukkitVersion());
        if (version != null && version.compareTo(OLDEST) < 0) {
            throw new IllegalStateException("Minetric needs Minecraft " + OLDEST + " or later; this server is " + version
                + ". On a network, install it on the proxy alone: it sends joins and sessions whatever the servers run.");
        }
        boolean folia = present("io.papermc.paper.threadedregions.RegionizedServer");
        if (folia || present("io.papermc.paper.event.player.AsyncChatEvent")) {
            try {
                return (BukkitCompat) Class.forName(PAPER).getConstructor(boolean.class).newInstance(folia);
            }
            catch (ReflectiveOperationException | LinkageError error) {
                throw new IllegalStateException("Minetric's Paper adapter failed to load: " + error, error);
            }
        }
        return new SpigotCompat();
    }

    static boolean present(String className) {
        try {
            Class.forName(className, false, CompatLoader.class.getClassLoader());
            return true;
        }
        catch (ClassNotFoundException | LinkageError error) {
            return false;
        }
    }
}
