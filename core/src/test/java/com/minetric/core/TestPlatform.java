package com.minetric.core;

import com.minetric.core.platform.OnlinePlayer;
import com.minetric.core.platform.Platform;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.platform.Scheduler;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A server in a test: players joined by hand, console commands kept, game work run at once. */
public final class TestPlatform implements Platform {

    public final TestLog log = new TestLog();
    public final List<String> commands = new ArrayList<>();
    /** Whose commands ran through {@link #runConsoleCommands} last */
    public UUID commandsFor;
    private final Map<UUID, Player> online = new LinkedHashMap<>();

    /** A player online here. */
    public static final class Player implements OnlinePlayer {
        private final UUID id;
        private final String name;
        public final List<String> messages = new ArrayList<>();

        Player(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        public UUID id() { return id; }
        public String name() { return name; }
        public String locale() { return "en_us"; }
        public void sendMessage(String text) { messages.add(text); }
        public String server() { return null; }
    }

    public Player join(String name) {
        Player player = new Player(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)), name);
        online.put(player.id, player);
        return player;
    }

    public void quit(UUID id) {
        online.remove(id);
    }

    public String kind() { return "test"; }
    public String serverVersion() { return "Test 1.0"; }
    public boolean isProxy() { return false; }
    public boolean behindProxy() { return false; }
    public boolean onlineMode() { return true; }
    public Path dataFolder() { return null; }
    public PlatformLog log() { return log; }

    public Scheduler scheduler() {
        return new Scheduler() {
            public void sync(Runnable task) { task.run(); }
            public void forPlayer(UUID player, long delayMillis, Runnable task) { if (online.containsKey(player)) task.run(); }
        };
    }

    public void runConsoleCommand(String command) { commands.add(command); }

    public void runConsoleCommands(List<String> lines, UUID player) {
        commandsFor = player;
        commands.addAll(lines);
    }
    public OnlinePlayer player(UUID id) { return online.get(id); }

    public OnlinePlayer player(String name) {
        for (Player player : online.values()) if (player.name.equalsIgnoreCase(name)) return player;
        return null;
    }

    public Collection<? extends OnlinePlayer> players() { return online.values(); }
    public InputStream resource(String path) { return TestPlatform.class.getResourceAsStream("/" + path); }
}
