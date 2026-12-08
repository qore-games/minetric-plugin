package com.minetric.core.queue;

import com.minetric.core.event.Event;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Events on their way to Minetric. {@link #add} queues one (any thread, never blocks); {@link #flush} runs on the
 * core's thread every few seconds: the spool's batches first, oldest first, then what is queued, per server, in
 * batches of the API's size.
 *
 * <ul>
 * <li>A temporary failure (no answer, 429, 5xx) is retried with backoff ({@code Retry-After} when given), then the
 * batch goes to the spool.</li>
 * <li>A key or server that doesn't work (401, 403, unknown server) is the owner's to fix: the batch is spooled and
 * sending pauses five minutes (or until {@code /minetric reload}), one error logged.</li>
 * <li>A server config.yml doesn't name that Minetric doesn't know (one spooled before its slug was fixed in
 * config.yml, one another plugin gave) never holds the rest back: its events go to config.yml's server when it names
 * only one, else they wait in the spool (until {@code keep-days}) while everything else is sent.</li>
 * <li>A body Minetric can't take is dropped and logged; a batch too large is split.</li>
 * <li>Events refused one by one are logged and dropped (sending them again would refuse them again).</li>
 * </ul>
 * Delivery is at least once: ids make a repeat harmless.
 */
public final class EventQueue {

    /** Waits between attempts; replaced in tests. */
    public interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    /** The servers config.yml names now ({@code game}, {@code servers}), read at each flush. */
    public interface Games {
        /** Whether config.yml names this server: a refusal of it is the config's to fix, and pauses sending */
        boolean named(String game);

        /** Where a spooled batch goes when Minetric doesn't know the server it was kept for: config.yml's own server when it names only one, else null */
        String fallback();

        /** Every server named, none to fall back to: how the queue ran before it knew the config */
        Games ALL = new Games() {
            @Override
            public boolean named(String game) {
                return true;
            }

            @Override
            public String fallback() {
                return null;
            }
        };
    }

    /** What a flush did. */
    public static final class Report {
        public int accepted;
        public int duplicates;
        public int rejected;
        public int spooled;
        public int dropped;
        public String failure;
    }

    private static final int MAX_ATTEMPTS = 3;
    private static final long PAUSE_MILLIS = 5 * 60_000L;
    /** Spooled batches sent per flush at most, so a long outage drains steadily */
    private static final int SPOOL_PER_FLUSH = 20;
    /** Queued events beyond this go to the spool at once */
    private static final int MAX_QUEUED = 20_000;

    private final Supplier<ApiClient> client;
    private final Games games;
    private final Spool spool;
    private final PlatformLog log;
    private final Clock clock;
    private final Sleeper sleeper;
    private final Map<String, List<Event>> queued = new LinkedHashMap<>();
    private int queuedCount;
    private long pausedUntil;
    private String pauseReason;
    private volatile String lastFailure;
    private volatile long lastSuccessAt;
    /** Servers already logged as unknown this run, so each is said once */
    private final java.util.Set<String> unknown = new java.util.HashSet<>();

    public EventQueue(Supplier<ApiClient> client, Spool spool, PlatformLog log, Clock clock, Sleeper sleeper) {
        this(client, Games.ALL, spool, log, clock, sleeper);
    }

    public EventQueue(Supplier<ApiClient> client, Games games, Spool spool, PlatformLog log, Clock clock, Sleeper sleeper) {
        this.client = client;
        this.games = games;
        this.spool = spool;
        this.log = log;
        this.clock = clock;
        this.sleeper = sleeper;
    }

    /** Queues an event for a server ({@code ""}: the key's). */
    public void add(String game, Event event) {
        Map<String, List<Event>> overflow = null;
        synchronized (queued) {
            queued.computeIfAbsent(game == null ? "" : game, key -> new ArrayList<>()).add(event);
            queuedCount++;
            // Minetric unreachable for long: what is queued goes to disk rather than grow in memory
            if (queuedCount > MAX_QUEUED) overflow = drainAll();
        }
        if (overflow != null) for (Map.Entry<String, List<Event>> entry : overflow.entrySet()) spool(entry.getKey(), entry.getValue());
    }

    public int queued() {
        synchronized (queued) {
            return queuedCount;
        }
    }

    public Spool spool() {
        return spool;
    }

    /** Why sending paused, or null. */
    public String paused() {
        return clock.millis() < pausedUntil ? pauseReason : null;
    }

    public String lastFailure() {
        return lastFailure;
    }

    /** When Minetric last took a batch (epoch ms), 0 never. */
    public long lastSuccessAt() {
        return lastSuccessAt;
    }

    /** Sending again at once (after a reload: the key may be fixed). */
    public void resume() {
        pausedUntil = 0;
        pauseReason = null;
        unknown.clear();
    }

    /** Sends the spool's batches then what is queued. Called from one thread at a time. */
    public Report flush() {
        Report report = new Report();
        ApiClient api = client.get();
        if (api == null || paused() != null) return report;

        int sent = 0;
        for (Path file : spool.files()) {
            if (sent++ >= SPOOL_PER_FLUSH || paused() != null) break;
            Spool.Stored stored = spool.read(file);
            if (stored == null) continue;
            Outcome outcome = deliverSpooled(api, stored, report, MAX_ATTEMPTS);
            // Sent, or never to be sent: the file goes; still failing: it stays, and so does the rest of the spool; a
            // server Minetric doesn't know: it stays, the rest goes on
            if (outcome == Outcome.FAILED) break;
            if (outcome != Outcome.UNKNOWN_GAME) spool.delete(file);
        }

        Map<String, List<Event>> batch;
        synchronized (queued) {
            batch = drainAll();
        }
        for (Map.Entry<String, List<Event>> entry : batch.entrySet()) {
            List<Event> events = entry.getValue();
            for (int start = 0; start < events.size(); start += api.maxBatch()) {
                List<Event> part = new ArrayList<>(events.subList(start, Math.min(events.size(), start + api.maxBatch())));
                Outcome outcome = paused() != null ? Outcome.FAILED : deliver(api, entry.getKey(), part, report, MAX_ATTEMPTS);
                if (outcome == Outcome.UNKNOWN_GAME) waits(entry.getKey());
                if (outcome == Outcome.FAILED || outcome == Outcome.UNKNOWN_GAME) {
                    report.spooled += part.size();
                    spool(entry.getKey(), part);
                }
            }
        }
        return report;
    }

    /**
     * At shutdown: everything queued goes to the spool first, so a slow or failing Minetric can't lose it however long
     * the server waits; then the spool is sent, one try per batch (no waiting between tries), until {@code deadline}
     * (epoch ms). What isn't sent stays on disk for the next start. {@code spooled}: the events written now.
     */
    public Report close(long deadline) {
        Report report = new Report();
        ApiClient api = client.get();
        // A file holds at most what one call takes
        int size = api == null ? 500 : api.maxBatch();
        Map<String, List<Event>> rest;
        synchronized (queued) {
            rest = drainAll();
        }
        for (Map.Entry<String, List<Event>> entry : rest.entrySet()) {
            List<Event> events = entry.getValue();
            for (int start = 0; start < events.size(); start += size) {
                List<Event> part = new ArrayList<>(events.subList(start, Math.min(events.size(), start + size)));
                report.spooled += part.size();
                spool(entry.getKey(), part);
            }
        }
        if (api == null || paused() != null) return report;
        for (Path file : spool.files()) {
            if (clock.millis() >= deadline) break;
            Spool.Stored stored = spool.read(file);
            if (stored == null) continue;
            Outcome outcome = deliverSpooled(api, stored, report, 1);
            if (outcome == Outcome.FAILED) break;
            if (outcome != Outcome.UNKNOWN_GAME) spool.delete(file);
        }
        return report;
    }

    /** UNKNOWN_GAME: refused for a server config.yml doesn't name; it waits, nothing pauses */
    private enum Outcome { SENT, FAILED, DROPPED, UNKNOWN_GAME }

    /**
     * A spooled batch, for the server it was kept for; one Minetric doesn't know (kept before the server's slug was
     * fixed in config.yml) goes to config.yml's server when it names only one.
     */
    private Outcome deliverSpooled(ApiClient api, Spool.Stored stored, Report report, int maxAttempts) {
        Outcome outcome = deliver(api, stored.game, stored.events, report, maxAttempts);
        if (outcome != Outcome.UNKNOWN_GAME) return outcome;
        String fallback = games.fallback();
        if (fallback == null || fallback.equals(stored.game)) return waits(stored.game);
        if (unknown.add(stored.game + "->" + fallback)) {
            log.warn("Minetric has no server \"" + stored.game + "\": its events waiting in the spool go to \"" + fallback
                + "\", the server config.yml names.");
        }
        return deliver(api, fallback, stored.events, report, maxAttempts);
    }

    /** Events for a server config.yml doesn't name and Minetric doesn't know: they stay in the spool, said once a run */
    private Outcome waits(String game) {
        if (unknown.add(game)) {
            log.error("Minetric refused events for \"" + game + "\", a server config.yml doesn't name (" + lastFailure + "). They wait in the "
                + "spool (delivery.keep-days) while the rest is sent; name it in config.yml, then /minetric reload.");
        }
        return Outcome.UNKNOWN_GAME;
    }

    private Outcome deliver(ApiClient api, String game, List<Event> events, Report report, int maxAttempts) {
        if (events.isEmpty()) return Outcome.SENT;
        for (int attempt = 1; ; attempt++) {
            try {
                ApiClient.BatchResult result = api.sendEvents(game, events);
                report.accepted += result.accepted;
                report.duplicates += result.duplicates;
                report.rejected += result.rejected.size();
                for (ApiClient.Rejected refused : result.rejected) {
                    Event event = refused.index >= 0 && refused.index < events.size() ? events.get(refused.index) : null;
                    log.warn("Minetric refused " + (event == null ? "an event" : event.type() + " " + event.id()) + ": " + refused.code + " (" + refused.message + ")");
                }
                lastSuccessAt = clock.millis();
                lastFailure = null;
                return Outcome.SENT;
            }
            catch (ApiException error) {
                lastFailure = error.code() + ": " + error.getMessage();
                report.failure = lastFailure;
                if (error.status() == 413 && events.size() > 1) {
                    int half = events.size() / 2;
                    Outcome first = deliver(api, game, new ArrayList<>(events.subList(0, half)), report, maxAttempts);
                    if (first == Outcome.FAILED || first == Outcome.UNKNOWN_GAME) return first;
                    Outcome second = deliver(api, game, new ArrayList<>(events.subList(half, events.size())), report, maxAttempts);
                    return second == Outcome.FAILED || second == Outcome.UNKNOWN_GAME ? second : Outcome.SENT;
                }
                // A server config.yml doesn't name: the caller says what becomes of its events, the rest goes on
                if (error.unknownGame() && !games.named(game)) return Outcome.UNKNOWN_GAME;
                if (error.configuration()) {
                    pausedUntil = clock.millis() + PAUSE_MILLIS;
                    pauseReason = error.code();
                    log.error("Minetric refused this server's key or server (" + error.code() + ": " + error.getMessage()
                        + "). Events wait in the spool; fix the config, then /minetric reload.");
                    return Outcome.FAILED;
                }
                if (!error.temporary()) {
                    report.dropped += events.size();
                    log.error("Minetric refused a batch of " + events.size() + " events (" + error.code() + ": " + error.getMessage() + "); dropped.");
                    return Outcome.DROPPED;
                }
                if (attempt >= maxAttempts) return Outcome.FAILED;
                long wait = error.retryAfterSeconds() > 0 ? Math.min(30_000L, error.retryAfterSeconds() * 1000L) : 1000L << (attempt - 1);
                try {
                    sleeper.sleep(wait);
                }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return Outcome.FAILED;
                }
            }
        }
    }

    private Map<String, List<Event>> drainAll() {
        Map<String, List<Event>> out = new LinkedHashMap<>(queued);
        queued.clear();
        queuedCount = 0;
        return out;
    }

    private void spool(String game, List<Event> events) {
        try {
            spool.save(game, events);
        }
        catch (IOException error) {
            log.error("Could not keep " + events.size() + " events in the spool: they are lost", error);
        }
    }
}
