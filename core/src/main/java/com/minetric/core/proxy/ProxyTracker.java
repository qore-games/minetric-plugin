package com.minetric.core.proxy;

import com.minetric.core.platform.JoinInfo;
import com.minetric.core.session.SessionTracker;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A proxy's view of its players (role {@code proxy}):
 *
 * <ul>
 * <li>a {@code player.joined} the first time a player enters each Minetric server on a day, with what their
 * connection said at login (the address they typed, their IP, whether the proxy authenticated them);</li>
 * <li>a session per Minetric server they play on, from entering it to leaving it, whole (a proxy can't see AFK
 * time), unless the backend runs Minetric itself ({@code sessions.proxy: auto}: it says so over
 * {@link BridgeMessage}, then it counts them with active time).</li>
 * </ul>
 */
public final class ProxyTracker {

    /** {@code sessions.proxy}: when the proxy counts sessions. */
    public enum Mode { AUTO, ALWAYS, NEVER }

    /** Where joins go: the queue. */
    public interface JoinSink {
        void joined(String game, UUID player, String name, JoinInfo info);
    }

    private static final class Connection {
        final String name;
        final JoinInfo info;
        volatile String server;

        Connection(String name, JoinInfo info) {
            this.name = name;
            this.info = info;
        }
    }

    private final Clock clock;
    private final SessionTracker sessions;
    private final JoinSink joins;
    private final Map<UUID, Connection> connections = new ConcurrentHashMap<>();
    /** Backends that said they run Minetric (they count their own sessions) */
    private final Set<String> managed = ConcurrentHashMap.newKeySet();
    private final Set<String> joinedToday = ConcurrentHashMap.newKeySet();
    private volatile LocalDate today;
    private volatile ServerGames games;
    private volatile Mode mode;

    public ProxyTracker(Clock clock, SessionTracker sessions, JoinSink joins, ServerGames games, Mode mode) {
        this.clock = clock;
        this.sessions = sessions;
        this.joins = joins;
        this.games = games;
        this.mode = mode;
    }

    public void settings(ServerGames games, Mode mode) {
        this.games = games;
        this.mode = mode;
    }

    /** A player logged in to the proxy. */
    public void login(UUID player, String name, JoinInfo info) {
        connections.put(player, new Connection(name, info));
    }

    /** A player is now on {@code server} (their first, or a switch). */
    public void connected(UUID player, String server) {
        Connection connection = connections.get(player);
        if (connection == null) return;
        String previous = connection.server;
        connection.server = server;
        String game = games.gameFor(server);
        rollDay();
        if (joinedToday.add(game + "|" + player)) joins.joined(game, player, connection.name, connection.info);

        boolean counts = counts(server);
        String open = sessions.game(player);
        // Same Minetric server, still counted here: the session goes on across the switch
        if (open != null && open.equals(game) && counts && previous != null && counts(previous)) return;
        sessions.end(player);
        if (counts) sessions.start(player, game);
    }

    /** A backend said it runs Minetric: from now on it counts its sessions; the proxy's open ones there are dropped. */
    public void backendManaged(String server) {
        if (!managed.add(server) || mode != Mode.AUTO) return;
        for (Map.Entry<UUID, Connection> entry : connections.entrySet()) {
            if (server.equals(entry.getValue().server)) sessions.discard(entry.getKey());
        }
    }

    public void disconnected(UUID player) {
        connections.remove(player);
        sessions.end(player);
    }

    /** The Minetric server a player is on, or null when they aren't on a backend. */
    public String gameOf(UUID player) {
        Connection connection = connections.get(player);
        return connection == null || connection.server == null ? null : games.gameFor(connection.server);
    }

    public Set<String> managedServers() {
        return managed;
    }

    private boolean counts(String server) {
        return mode == Mode.ALWAYS || (mode == Mode.AUTO && !managed.contains(server));
    }

    private void rollDay() {
        LocalDate now = clock.instant().atOffset(ZoneOffset.UTC).toLocalDate();
        if (!now.equals(today)) {
            today = now;
            joinedToday.clear();
        }
    }
}
