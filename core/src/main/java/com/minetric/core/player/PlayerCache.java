package com.minetric.core.player;

import com.google.gson.JsonObject;
import com.minetric.api.PlayerState;
import com.minetric.core.partner.PartnerFeed;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import com.minetric.core.util.Json;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What placeholders and other plugins read about the players online on this game server: their state on Minetric
 * ({@code GET /v1/players}), read when they join and again every 10 minutes while it can still change (their
 * qualification pending, a gift not claimed yet), and the creator of the address they typed, from the partner feed.
 * Reading it never calls Minetric: safe from any thread, every tick.
 *
 * <p>It reads nothing until something uses it ({@link #activate()}: PlaceholderAPI, another plugin's
 * {@code cachedPlayer}, {@code gifts.claim-on-join}), so a server that shows none of it costs Minetric nothing.</p>
 */
public final class PlayerCache {

    /** A player Minetric doesn't know yet (their first join is on its way) is read again after these */
    static final long[] UNKNOWN_RETRIES = {10_000L, 30_000L, 90_000L};
    static final long REFRESH_MILLIS = 10 * 60_000L;
    /** Reads per tick at most, so a restart with a full server doesn't hold the core's thread */
    static final int READS_PER_TICK = 20;

    private final Clock clock;
    private final Supplier<ApiClient> client;
    private final Supplier<String> game;
    private final PartnerFeed feed;
    private final PlatformLog log;
    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();
    private volatile boolean active;
    private volatile Consumer<UUID> giftReady = id -> { };

    /** One online player: what Minetric said, the address they typed. */
    static final class Entry {
        final UUID id;
        final String address;
        final String joinedVia;
        volatile JsonObject state;
        volatile boolean unknown;
        volatile boolean claimed;
        long dueAt;
        int unknownReads;

        Entry(UUID id, String address, String joinedVia, long dueAt) {
            this.id = id;
            this.address = address;
            this.joinedVia = joinedVia;
            this.dueAt = dueAt;
        }
    }

    public PlayerCache(Clock clock, Supplier<ApiClient> client, Supplier<String> game, PartnerFeed feed, PlatformLog log) {
        this.clock = clock;
        this.client = client;
        this.game = game;
        this.feed = feed;
        this.log = log;
    }

    /** Starts reading players (their reads are due at once). Idempotent. */
    public void activate() {
        active = true;
    }

    public boolean active() {
        return active;
    }

    /** Called on the core's thread after a read finds a gift waiting (claim-on-join). */
    public void onGiftReady(Consumer<UUID> listener) {
        this.giftReady = listener;
    }

    /** A player joined ({@code host} the address they typed, raw, or null when unknown). */
    public void joined(UUID id, String host) {
        entries.put(id, new Entry(id, PartnerFeed.host(host), feed.partnerForHost(host), clock.millis()));
    }

    public void quit(UUID id) {
        entries.remove(id);
    }

    /** Every second on the core's thread: reads what is due. */
    public void tick() {
        if (!active || client.get() == null) return;
        long now = clock.millis();
        List<Entry> due = new ArrayList<>();
        for (Entry entry : entries.values()) if (entry.dueAt <= now) due.add(entry);
        due.sort((a, b) -> Long.compare(a.dueAt, b.dueAt));
        for (int i = 0; i < due.size() && i < READS_PER_TICK; i++) read(due.get(i), now);
    }

    /** Events just went out (a first join among them, maybe): players Minetric didn't know are read again now. */
    public void eventsSent() {
        long now = clock.millis();
        for (Entry entry : entries.values()) if (entry.unknown && entry.dueAt > now) entry.dueAt = now;
    }

    private void read(Entry entry, long now) {
        ApiClient api = client.get();
        try {
            JsonObject state = api.player(game.get(), entry.id.toString());
            if (!entries.containsKey(entry.id)) return;
            if (state == null) {
                entry.unknown = true;
                entry.dueAt = entry.unknownReads < UNKNOWN_RETRIES.length ? now + UNKNOWN_RETRIES[entry.unknownReads++] : now + REFRESH_MILLIS;
                return;
            }
            entry.unknown = false;
            entry.state = state;
            JsonObject welcome = Json.object(state, "welcome");
            entry.claimed = welcome != null && Json.bool(welcome, "claimed", false);
            String qualification = Json.string(state, "qualification");
            boolean settled = !"pending".equals(qualification) && !"review".equals(qualification) && (welcome == null || entry.claimed);
            entry.dueAt = settled ? Long.MAX_VALUE : now + REFRESH_MILLIS;
            if (welcome != null && !entry.claimed) giftReady.accept(entry.id);
        }
        catch (ApiException error) {
            entry.dueAt = now + (error.temporary() ? Math.max(30_000L, error.retryAfterSeconds() * 1000) : REFRESH_MILLIS);
            if (!error.temporary()) log.warn("Could not read a player from Minetric: " + error.code() + " (" + error.getMessage() + ")");
        }
    }

    /** A claim went through (here or, by its answer, on another server): the gift shows claimed at once. */
    public void claimed(UUID id) {
        Entry entry = entries.get(id);
        if (entry != null) entry.claimed = true;
    }

    /**
     * A player as last read, or empty when not online here or not read yet. A player Minetric doesn't know yet (their
     * first join is on its way) shows what that join will say: the creator of the address they typed.
     */
    public Optional<PlayerState> get(UUID id) {
        Entry entry = entries.get(id);
        if (entry == null) return Optional.empty();
        JsonObject state = entry.state;
        if (state == null) {
            if (!entry.unknown) return Optional.empty();
            PartnerFeed.Reward reward = feed.reward(entry.joinedVia);
            return Optional.of(new PlayerState(id, null, entry.joinedVia == null ? null : "partner", feed.name(entry.joinedVia), entry.joinedVia,
                entry.joinedVia == null ? null : "pending", reward == null ? null : entry.joinedVia, entry.claimed, reward == null ? null : reward.name, entry.joinedVia));
        }
        JsonObject source = Json.object(state, "source");
        JsonObject welcome = Json.object(state, "welcome");
        String partner = Json.string(source, "partner");
        String giftPartner = Json.string(welcome, "partner");
        PartnerFeed.Reward reward = feed.reward(giftPartner);
        String sourceName = Json.string(source, "name");
        if (sourceName == null && partner != null) sourceName = feed.name(partner);
        return Optional.of(new PlayerState(id, firstSeen(state), Json.string(source, "kind"), sourceName, partner, Json.string(state, "qualification"),
            welcome == null ? null : giftPartner, entry.claimed, reward == null ? null : reward.name, entry.joinedVia));
    }

    /** The address a player typed to join this time, as Minetric compares it, or null. */
    public String address(UUID id) {
        Entry entry = entries.get(id);
        return entry == null ? null : entry.address;
    }

    /** The creator whose address a player typed to join this time, or null. */
    public String joinedVia(UUID id) {
        Entry entry = entries.get(id);
        return entry == null ? null : entry.joinedVia;
    }

    public int size() {
        return entries.size();
    }

    private static Instant firstSeen(JsonObject state) {
        String text = Json.string(state, "first_seen_at");
        try {
            return text == null ? null : Instant.parse(text);
        }
        catch (RuntimeException unreadable) {
            return null;
        }
    }
}
