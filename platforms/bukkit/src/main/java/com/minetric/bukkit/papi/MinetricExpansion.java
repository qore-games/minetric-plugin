package com.minetric.bukkit.papi;

import com.minetric.core.player.Placeholders;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code %minetric_<name>%} for PlaceholderAPI (docs/placeholders.md): the core's {@link Placeholders}, which only
 * read what Minetric said when the player joined, never Minetric itself, so holograms, scoreboards and menus may ask
 * as often as they like, from any thread. Only loaded when the server has PlaceholderAPI ({@link PlaceholderHook}).
 */
public final class MinetricExpansion extends PlaceholderExpansion {

    private final Placeholders placeholders;
    private final String version;

    MinetricExpansion(Placeholders placeholders, String version) {
        this.placeholders = placeholders;
        this.version = version;
    }

    @Override
    public String getIdentifier() {
        return "minetric";
    }

    @Override
    public String getAuthor() {
        return "Qore Games";
    }

    @Override
    public String getVersion() {
        return version;
    }

    /** Ours, not a downloaded expansion: kept through {@code /papi reload}. */
    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public List<String> getPlaceholders() {
        List<String> out = new ArrayList<>();
        for (String name : Placeholders.NAMES) out.add("%minetric_" + name + "%");
        return out;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        return placeholders.resolve(player == null ? null : player.getUniqueId(), params, PlaceholderAPIPlugin.booleanTrue(), PlaceholderAPIPlugin.booleanFalse());
    }
}
