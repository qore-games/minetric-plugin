package com.minetric.bukkit;

import com.minetric.core.command.MinetricCommand;
import com.minetric.core.platform.CommandSource;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/** {@code /minetric} on Bukkit: the console (and command blocks, stores' delivery) or a player with the permission. */
final class BukkitCommand implements CommandExecutor, TabCompleter {

    private final MinetricCommand command;

    BukkitCommand(MinetricCommand command) {
        this.command = command;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command bukkit, String label, String[] args) {
        command.execute(source(sender), args);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command bukkit, String label, String[] args) {
        return command.complete(source(sender), args);
    }

    private static CommandSource source(CommandSender sender) {
        return new CommandSource() {
            @Override
            public boolean isConsole() {
                return !(sender instanceof Player);
            }

            @Override
            public boolean hasPermission(String permission) {
                return sender.hasPermission(permission);
            }

            @Override
            public void reply(Tone tone, String text) {
                sender.sendMessage("§6[Minetric] " + colour(tone) + text);
            }

            @Override
            public UUID playerId() {
                return sender instanceof Player ? ((Player) sender).getUniqueId() : null;
            }
        };
    }

    static String colour(CommandSource.Tone tone) {
        switch (tone) {
            case SUCCESS: return "§a";
            case ERROR: return "§c";
            case MUTED: return "§7";
            default: return "§f";
        }
    }
}
