package com.minetric.bukkit;

import com.minetric.bukkit.compat.BukkitCompat;
import com.minetric.core.platform.OnlinePlayer;
import org.bukkit.entity.Player;

import java.util.UUID;

/** A Bukkit player as the core sees it. */
final class BukkitPlayer implements OnlinePlayer {

    private final Player player;
    private final BukkitCompat compat;

    BukkitPlayer(Player player, BukkitCompat compat) {
        this.player = player;
        this.compat = compat;
    }

    @Override
    public UUID id() {
        return player.getUniqueId();
    }

    @Override
    public String name() {
        return player.getName();
    }

    @Override
    public String locale() {
        return compat.locale(player);
    }

    @Override
    public void sendMessage(String text) {
        player.sendMessage(text);
    }

    @Override
    public String server() {
        return null;
    }
}
