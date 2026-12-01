package com.minetric.core.session;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.minetric.core.util.Files2;
import com.minetric.core.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Players' sessions, one open per player, sent as {@code player.session} when it ends.
 *
 * <ul>
 * <li>On a game server, active time counts (Minetric's qualification rules count active minutes): a player is active
 * while they did something (moved, looked around, chatted, ran a command) within {@code afk-after}. {@link #sample()}
 * adds the active part of each interval since the last sample.</li>
 * <li>On a proxy activity can't be seen: the whole session counts ({@code active_seconds} left out).</li>
 * <li>A session is cut at midnight UTC, so each day gets its own (Minetric counts active days).</li>
 * <li>Open sessions are written to {@code sessions.json} every minute: after a crash they end at their last
 * checkpoint ({@link #recover()}), so nothing is lost but the last minute.</li>
 * </ul>
 */
public final class SessionTracker {

    /** Where finished sessions go: the queue. */
    public interface Sink {
        /** @param activeSeconds null when activity isn't measured */
        void session(String game, UUID player, Instant start, Instant end, Long activeSeconds);
    }

    private static final class Open {
        final UUID player;
        final String game;
        Instant start;
        /** Activity sampled up to here */
        long sampledAt;
        long activeMillis;
        volatile long lastActivity;

        Open(UUID player, String game, Instant start) {
            this.player = player;
            this.game = game;
            this.start = start;
            this.sampledAt = start.toEpochMilli();
            this.lastActivity = start.toEpochMilli();
        }
    }

    private final Clock clock;
    private final boolean countActivity;
    private final Sink sink;
    private final Path checkpointFile;
    private volatile long afkAfterMillis;
    private final Map<UUID, Open> open = new ConcurrentHashMap<>();

    public SessionTracker(Clock clock, long afkAfterMillis, boolean countActivity, Sink sink, Path checkpointFile) {
        this.clock = clock;
        this.afkAfterMillis = afkAfterMillis;
        this.countActivity = countActivity;
        this.sink = sink;
        this.checkpointFile = checkpointFile;
    }

    public void afkAfter(long millis) {
        this.afkAfterMillis = millis;
    }

    /** Opens a session; one already open for the player ends first. */
    public void start(UUID player, String game) {
        end(player);
        open.put(player, new Open(player, game, clock.instant()));
    }

    /** The player did something: active from now until {@code afk-after} without anything. */
    public void activity(UUID player) {
        Open session = open.get(player);
        if (session != null) session.lastActivity = clock.millis();
    }

    /** Ends and sends the player's session, if one is open. */
    public void end(UUID player) {
        Open session = open.remove(player);
        if (session != null) close(session, clock.millis());
    }

    /** Forgets the player's session without sending it (a proxy learnt the server counts it itself). */
    public void discard(UUID player) {
        open.remove(player);
    }

    public boolean isOpen(UUID player) {
        return open.containsKey(player);
    }

    /** The game of the player's open session, or null. */
    public String game(UUID player) {
        Open session = open.get(player);
        return session == null ? null : session.game;
    }

    public int openCount() {
        return open.size();
    }

    /** Adds active time up to now, and cuts the sessions that crossed midnight UTC. Every few seconds. */
    public void sample() {
        long now = clock.millis();
        for (Open session : open.values()) {
            synchronized (session) {
                long midnight = nextMidnight(session.start);
                if (now >= midnight) {
                    accrue(session, midnight);
                    emit(session, midnight);
                    session.start = Instant.ofEpochMilli(midnight);
                    session.sampledAt = midnight;
                    session.activeMillis = 0;
                }
                accrue(session, now);
            }
        }
    }

    /** Ends every open session (the server stops), and the checkpoint with them: nothing is left to recover. */
    public void endAll() {
        for (UUID player : new ArrayList<>(open.keySet())) end(player);
        if (checkpointFile == null) return;
        try {
            Files.deleteIfExists(checkpointFile);
        }
        catch (IOException ignored) {
            // recovered at the next start: the same ids, so Minetric counts them once
        }
    }

    /** Writes the open sessions to the checkpoint file. Every minute. */
    public void checkpoint() throws IOException {
        if (checkpointFile == null) return;
        sample();
        JsonArray list = new JsonArray();
        for (Open session : open.values()) {
            synchronized (session) {
                JsonObject item = new JsonObject();
                item.addProperty("player", session.player.toString());
                item.addProperty("game", session.game);
                item.addProperty("start", session.start.toString());
                item.addProperty("sampled_at", session.sampledAt);
                item.addProperty("active_ms", session.activeMillis);
                list.add(item);
            }
        }
        Files2.writeAtomically(checkpointFile, Json.bytes(list), false);
    }

    /**
     * Sends the sessions a previous run left open (it crashed or was killed), ending at their last checkpoint, and
     * empties the file. At start, before any player joins.
     */
    public int recover() {
        if (checkpointFile == null || !Files.isRegularFile(checkpointFile)) return 0;
        int recovered = 0;
        try {
            JsonElement root = com.google.gson.JsonParser.parseString(new String(Files.readAllBytes(checkpointFile), java.nio.charset.StandardCharsets.UTF_8));
            if (root.isJsonArray()) for (JsonElement item : root.getAsJsonArray()) {
                if (!item.isJsonObject()) continue;
                JsonObject json = item.getAsJsonObject();
                try {
                    UUID player = UUID.fromString(Json.string(json, "player"));
                    Instant start = Instant.parse(Json.string(json, "start"));
                    Instant end = Instant.ofEpochMilli(Json.number(json, "sampled_at", start.toEpochMilli()));
                    if (end.isAfter(start.plusSeconds(1))) {
                        Long active = countActivity ? Math.min(Json.number(json, "active_ms", 0) / 1000, end.getEpochSecond() - start.getEpochSecond()) : null;
                        sink.session(Json.string(json, "game"), player, start, end, active);
                        recovered++;
                    }
                }
                catch (RuntimeException ignored) {
                    // a damaged entry: skipped
                }
            }
            Files.deleteIfExists(checkpointFile);
        }
        catch (IOException | RuntimeException error) {
            return recovered;
        }
        return recovered;
    }

    private void accrue(Open session, long until) {
        if (until <= session.sampledAt) return;
        if (countActivity) {
            // Active from the last sample to whichever comes first: now, or the moment they went AFK
            long activeUntil = Math.min(until, session.lastActivity + afkAfterMillis);
            if (activeUntil > session.sampledAt) session.activeMillis += activeUntil - session.sampledAt;
        }
        session.sampledAt = until;
    }

    private void close(Open session, long until) {
        synchronized (session) {
            long midnight = nextMidnight(session.start);
            if (until >= midnight) {
                accrue(session, midnight);
                emit(session, midnight);
                session.start = Instant.ofEpochMilli(midnight);
                session.sampledAt = midnight;
                session.activeMillis = 0;
            }
            accrue(session, until);
            emit(session, until);
        }
    }

    private void emit(Open session, long end) {
        long length = end - session.start.toEpochMilli();
        if (length < 1000) return;
        Long active = countActivity ? Math.min(session.activeMillis, length) / 1000 : null;
        sink.session(session.game, session.player, session.start, Instant.ofEpochMilli(end), active);
    }

    private static long nextMidnight(Instant start) {
        LocalDate day = start.atOffset(ZoneOffset.UTC).toLocalDate();
        return day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    }
}
