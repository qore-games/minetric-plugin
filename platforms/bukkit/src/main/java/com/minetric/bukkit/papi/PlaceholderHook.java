package com.minetric.bukkit.papi;

import com.minetric.core.player.Placeholders;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

/**
 * Registers {@link MinetricExpansion} and fills PlaceholderAPI's values in gift commands. The only way in from the
 * plugin, called once PlaceholderAPI is known to be there: PlaceholderAPI's classes are loaded with this one, never on
 * a server without it.
 */
public final class PlaceholderHook {

    private final MinetricExpansion expansion;

    private PlaceholderHook(MinetricExpansion expansion) {
        this.expansion = expansion;
    }

    /** The hook when PlaceholderAPI is enabled and took the expansion, else null. */
    public static PlaceholderHook register(Plugin plugin, Placeholders placeholders) {
        Plugin papi = plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI");
        if (papi == null || !papi.isEnabled()) return null;
        MinetricExpansion expansion = new MinetricExpansion(placeholders, plugin.getDescription().getVersion());
        return expansion.register() ? new PlaceholderHook(expansion) : null;
    }

    public void unregister() {
        expansion.unregister();
    }

    /** Every {@code %…%} of a text filled in for a player, as PlaceholderAPI does (gifts.commands). */
    public static String fill(OfflinePlayer player, String text) {
        return PlaceholderAPI.setPlaceholders(player, text);
    }
}
