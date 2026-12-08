package com.minetric.core;

import com.google.gson.JsonObject;
import com.minetric.api.GiftResult;
import com.minetric.api.Marker;
import com.minetric.api.MarkerResult;
import com.minetric.api.Minetric;
import com.minetric.api.MinetricProvider;
import com.minetric.api.Partner;
import com.minetric.api.PlayerState;
import com.minetric.api.Purchase;
import com.minetric.api.PurchaseStatus;
import com.minetric.core.command.MinetricCommand;
import com.minetric.core.config.ConfigLoader;
import com.minetric.core.config.ConfigMigrations;
import com.minetric.core.config.MinetricConfig;
import com.minetric.core.event.Events;
import com.minetric.core.gift.GiftService;
import com.minetric.core.http.HttpTransport;
import com.minetric.core.http.UrlConnectionTransport;
import com.minetric.core.partner.PartnerFeed;
import com.minetric.core.platform.JoinInfo;
import com.minetric.core.platform.OnlinePlayer;
import com.minetric.core.platform.Platform;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.platform.Role;
import com.minetric.core.player.Placeholders;
import com.minetric.core.player.PlayerCache;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import com.minetric.core.protocol.v1.V1Client;
import com.minetric.core.proxy.BridgeMessage;
import com.minetric.core.proxy.ProxyTracker;
import com.minetric.core.proxy.ServerGames;
import com.minetric.core.queue.EventQueue;
import com.minetric.core.queue.Spool;
import com.minetric.core.session.SessionTracker;
import com.minetric.core.util.Json;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * The plugin, whatever the platform (docs/architecture.md): the platform module creates one with its
 * {@link Platform}, calls {@link #enable()} and {@link #disable()}, and forwards its events ({@link #playerJoined},
 * {@link #proxyConnected}…). Everything that talks to Minetric runs on the core's own thread ("Minetric"), never on
 * the server's.
 */
public final class MinetricCore implements Minetric {

    private static final long TICK_MILLIS = 1000;
    private static final long SAMPLE_MILLIS = 10_000;
    private static final long CHECKPOINT_MILLIS = 60_000;
    private static final long FEED_MILLIS = 60_000;
    private static final long EXPIRE_MILLIS = 3_600_000;

    private final Platform platform;
    private final PlatformLog log;
    private final String version;
    private final Clock clock;
    private final HttpTransport transport;
    private final MinetricCommand command = new MinetricCommand(this);
    private final PartnerFeed feed = new PartnerFeed();
    private final PlayerCache cache;
    private final Placeholders placeholders;

    private ScheduledExecutorService worker;
    private ScheduledFuture<?> ticker;
    private volatile MinetricConfig config;
    private volatile Role role;
    private volatile ApiClient client;
    private EventQueue queue;
    private SessionTracker sessions;
    private GiftService gifts;
    private ProxyTracker proxy;
    private volatile String feedProblem;
    private long lastFlush;
    private long lastSample;
    private long lastCheckpoint;
    private long lastFeed = Long.MIN_VALUE / 2;
    private long lastExpire;

    public MinetricCore(Platform platform, String version) {
        this(platform, version, Clock.systemUTC(), new UrlConnectionTransport(10_000, 20_000));
    }

    public MinetricCore(Platform platform, String version, Clock clock, HttpTransport transport) {
        this.platform = platform;
        this.log = platform.log();
        this.version = version;
        this.clock = clock;
        this.transport = transport;
        this.cache = new PlayerCache(clock, () -> client, () -> config.game, feed, log);
        this.placeholders = new Placeholders(cache, feed);
    }

    // ---- life ----------------------------------------------------------------------------------------------------

    public void enable() throws IOException {
        worker = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "Minetric");
            thread.setDaemon(true);
            return thread;
        });
        ConfigLoader.Loaded loaded = loadConfig();
        Path data = platform.dataFolder();
        queue = new EventQueue(() -> client, new ConfiguredGames(), new Spool(data.resolve("spool"), clock), log, clock, Thread::sleep);
        sessions = new SessionTracker(clock, config.afkAfterSeconds * 1000, role != Role.PROXY, this::sessionEnded, data.resolve("sessions.json"));
        int recovered = sessions.recover();
        if (role == Role.PROXY) {
            proxy = new ProxyTracker(clock, sessions, this::proxyJoined, new ServerGames(config.servers, config.game), config.proxySessions);
        }
        gifts = new GiftService(platform, () -> client, player -> gameFor(null, player), feed, cache, () -> queue.flush(), data.resolve("gifts.json"), giftSettings());
        cache.onGiftReady(this::claimOnJoin);
        if (config.claimOnJoin && role != Role.PROXY) cache.activate();
        ticker = worker.scheduleWithFixedDelay(this::tick, TICK_MILLIS, TICK_MILLIS, TimeUnit.MILLISECONDS);
        MinetricProvider.register(this);

        log.info("Minetric " + version + " on " + platform.serverVersion() + ": role " + role.label()
            + (config.game.isEmpty() ? "" : ", server " + config.game) + ", API v" + client().map(ApiClient::version).orElse(config.apiVersion));
        if (loaded.migration.changed()) log.info("config.yml moved from version " + loaded.migration.from + " to " + loaded.migration.to + " (the old one is config.v" + loaded.migration.from + ".yml.bak): " + loaded.migration.steps);
        if (!config.hasKey()) log.warn("No api-key in plugins/" + platform.dataFolder().getFileName() + "/config.yml: nothing is sent until you add one (events wait on disk).");
        if (recovered > 0) log.info("Sent " + recovered + " sessions the last run left open.");
        if (role == Role.BACKEND) log.info("Behind a proxy: install Minetric on the proxy too: it sends the joins.");
        for (String problem : config.problems) log.warn("config.yml: " + problem);
    }

    public void disable() {
        MinetricProvider.unregister();
        if (ticker != null) ticker.cancel(false);
        if (worker == null) return;
        try {
            // Sessions end now and everything goes to disk; then 10 s to send it, the rest waits for the next start
            long deadline = clock.millis() + 10_000;
            worker.submit(() -> {
                sessions.endAll();
                queue.close(deadline);
            }).get(15, TimeUnit.SECONDS);
        }
        catch (Exception error) {
            log.error("Minetric could not send everything before stopping: what remains is sent at the next start", error);
        }
        worker.shutdownNow();
    }

    /** Reads config.yml again; returns its problems. */
    public List<String> reload() {
        try {
            loadConfig();
        }
        catch (IOException | RuntimeException error) {
            return java.util.Collections.singletonList("config.yml could not be read: " + error.getMessage() + " (kept the previous one)");
        }
        queue.resume();
        feed.reset();
        feedProblem = null;
        lastFeed = Long.MIN_VALUE / 2;
        sessions.afkAfter(config.afkAfterSeconds * 1000);
        gifts.settings(giftSettings());
        if (config.claimOnJoin && role != Role.PROXY) cache.activate();
        if (proxy != null) proxy.settings(new ServerGames(config.servers, config.game), config.proxySessions);
        return config.problems;
    }

    private ConfigLoader.Loaded loadConfig() throws IOException {
        InputStream template = platform.resource("config.yml");
        if (template == null) throw new IOException("config.yml template missing from the jar");
        ConfigLoader.Loaded loaded = new ConfigLoader(ConfigMigrations.standard()).load(platform.dataFolder(), ConfigLoader.read(template));
        MinetricConfig next = loaded.config;
        Role nextRole = platform.isProxy() ? Role.PROXY : next.role != null && next.role != Role.PROXY ? next.role : platform.behindProxy() ? Role.BACKEND : Role.STANDALONE;
        if (role != null && nextRole != role) log.warn("role changes with a restart, not a reload: staying " + role.label());
        else role = nextRole;
        config = next;
        client = next.hasKey() ? new V1Client(next.apiUrl, next.apiKey, userAgent(), transport) : null;
        return loaded;
    }

    private GiftService.Settings giftSettings() {
        return new GiftService.Settings(config.giftCommands, config.claimOnJoin);
    }

    private String userAgent() {
        return "Minetric-Plugin/" + version + " (" + platform.kind() + "; " + platform.serverVersion() + "; Java " + System.getProperty("java.version") + ")";
    }

    /** Every second, on the core's thread: whatever is due. */
    private void tick() {
        long now = clock.millis();
        try {
            if (now - lastSample >= SAMPLE_MILLIS) {
                lastSample = now;
                sessions.sample();
            }
            if (now - lastFlush >= config.flushEverySeconds * 1000) {
                lastFlush = now;
                EventQueue.Report report = queue.flush();
                if (report.accepted > 0) cache.eventsSent();
                if (config.debug && report.accepted + report.duplicates + report.rejected + report.spooled > 0) {
                    log.info("Sent " + report.accepted + " events (" + report.duplicates + " known, " + report.rejected + " refused, " + report.spooled + " to disk)");
                }
            }
            if (now - lastCheckpoint >= CHECKPOINT_MILLIS) {
                lastCheckpoint = now;
                sessions.checkpoint();
            }
            if (client != null && now - lastFeed >= FEED_MILLIS) {
                lastFeed = now;
                refreshFeed();
            }
            cache.tick();
            if (now - lastExpire >= EXPIRE_MILLIS) {
                lastExpire = now;
                int dropped = queue.spool().expire(Duration.ofDays(config.keepDays));
                if (dropped > 0) log.warn(dropped + " events waited on disk more than " + config.keepDays + " days and were dropped.");
            }
        }
        catch (IOException | RuntimeException error) {
            log.error("Minetric's background work failed once", error);
        }
    }

    private void refreshFeed() {
        ApiClient api = client;
        if (api == null) return;
        try {
            feed.refresh(api, config.game);
            feedProblem = null;
        }
        catch (ApiException error) {
            String problem = error.code() + ": " + error.getMessage();
            if (!problem.equals(feedProblem) && !error.temporary()) log.warn("Could not read your creators from Minetric (" + problem + ")");
            feedProblem = problem;
        }
    }

    // ---- what platforms forward ------------------------------------------------------------------------------------

    /** A player joined this game server ({@code info} null when the platform can't tell). */
    public void playerJoined(OnlinePlayer player, JoinInfo info) {
        if (role == Role.PROXY) return;
        if (role == Role.STANDALONE && info != null && info.host() != null && info.ip() != null) {
            queue.add(config.game, Events.joined(config.game, player.id(), player.name(), info, clock.instant()));
        }
        sessions.start(player.id(), config.game);
        cache.joined(player.id(), info == null ? null : info.host());
    }

    public void playerQuit(UUID player) {
        if (role == Role.PROXY) return;
        sessions.end(player);
        cache.quit(player);
    }

    /** A read found a gift waiting: with {@code gifts.claim-on-join}, claimed now (the core's thread). */
    private void claimOnJoin(UUID player) {
        if (!config.claimOnJoin) return;
        GiftResult result = gifts.claim(player);
        if (result.status() == GiftResult.Status.FAILED) log.warn("Could not claim a welcome gift at join: " + result.message() + " (tried again in 10 minutes)");
    }

    /** The player did something: moved, looked around, chatted, ran a command. Cheap: called often. */
    public void activity(UUID player) {
        sessions.activity(player);
    }

    /** Whether this game server tells its proxy it runs Minetric ({@link #bridgeHello()} on each join). */
    public boolean sendsBridgeHello() {
        return role == Role.BACKEND;
    }

    public byte[] bridgeHello() {
        return BridgeMessage.hello(version, config.game).encode();
    }

    public void proxyLogin(UUID player, String name, JoinInfo info) {
        if (proxy != null) proxy.login(player, name, info);
    }

    public void proxyConnected(UUID player, String server) {
        if (proxy != null) proxy.connected(player, server);
    }

    public void proxyDisconnected(UUID player) {
        if (proxy != null) proxy.disconnected(player);
    }

    /** A backend sent a message on {@link BridgeMessage#CHANNEL}. */
    public void bridgeMessage(String server, byte[] data) {
        if (proxy == null) return;
        BridgeMessage message = BridgeMessage.decode(data);
        if (message == null || !message.isHello()) return;
        if (!proxy.managedServers().contains(server)) {
            log.info("Server " + server + " runs Minetric " + message.plugin() + ": it counts its own sessions, with active time.");
        }
        proxy.backendManaged(server);
    }

    private void sessionEnded(String game, UUID player, Instant start, Instant end, Long activeSeconds) {
        queue.add(game, Events.session(game, player, start, end, activeSeconds));
    }

    private void proxyJoined(String game, UUID player, String name, JoinInfo info) {
        if (info.host() == null || info.ip() == null) return;
        queue.add(game, Events.joined(game, player, name, info, clock.instant()));
    }

    // ---- for the command ----------------------------------------------------------------------------------------

    /** The platform the core runs on (the API's {@link #platform()} is its name). */
    public Platform host() { return platform; }
    public MinetricCommand command() { return command; }
    public Role role() { return role; }
    public MinetricConfig config() { return config; }
    /** The {@code %minetric_…%} values, for the PlaceholderAPI expansion. */
    public Placeholders placeholders() { return placeholders; }

    /** The servers config.yml names, as it reads now (a reload changes them): what the queue does with unknown ones */
    private final class ConfiguredGames implements EventQueue.Games {
        @Override
        public boolean named(String game) {
            MinetricConfig current = config;
            return current.game.equals(game) || current.servers.containsKey(game);
        }

        @Override
        public String fallback() {
            MinetricConfig current = config;
            return current.servers.isEmpty() ? current.game : null;
        }
    }

    /** The Minetric server a call is about: the one given, else the player's (a proxy), else the configured one. */
    public String gameFor(String given, UUID player) {
        if (given != null && !given.trim().isEmpty()) return given.trim().toLowerCase(java.util.Locale.ROOT);
        String playing = proxy == null || player == null ? null : proxy.gameOf(player);
        return playing != null ? playing : config.game;
    }

    public List<String> statusLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Minetric " + version + " on " + platform.serverVersion() + " · role " + role.label() + " · API v" + config.apiVersion);
        lines.add("Server: " + (config.game.isEmpty() ? "the key's own" : config.game) + " · key " + (config.hasKey() ? config.apiKey.substring(0, Math.min(8, config.apiKey.length())) + "…" : "missing"));
        long last = queue.lastSuccessAt();
        lines.add("Queue: " + queue.queued() + " waiting, " + queue.spool().size() + " on disk · last sent " + (last == 0 ? "never" : ((clock.millis() - last) / 1000) + " s ago"));
        if (queue.paused() != null) lines.add("Paused: Minetric refused the key or server (" + queue.paused() + "); fix config.yml, then /minetric reload");
        else if (queue.lastFailure() != null) lines.add("Last failure: " + queue.lastFailure());
        lines.add("Sessions: " + sessions.openCount() + " open" + (role == Role.PROXY ? " (on " + proxy.managedServers().size() + " backends Minetric counts them itself)" : ", AFK after " + config.afkAfterSeconds + " s"));
        lines.add("Creators: " + feed.partners().size() + (feedProblem == null ? "" : " (" + feedProblem + ")") + " · welcome gifts: " + config.giftCommands.size()
            + (config.giftCommands.size() == 1 ? " command" : " commands") + (config.claimOnJoin ? ", claimed at join" : ", claimed with /minetric claim"));
        if (role != Role.PROXY) lines.add("Players: " + cache.size() + " online" + (cache.active() ? ", read from Minetric for placeholders" : ", not read (no placeholder asked yet)"));
        return lines;
    }

    /** Checks the key and server: reads the partner feed. */
    public CompletableFuture<String> test() {
        return onWorker(() -> {
            ApiClient api = client;
            if (api == null) throw new IllegalStateException("No api-key in config.yml");
            try {
                feed.refresh(api, config.game);
                return "Minetric answered: the key works" + (config.game.isEmpty() ? "" : " for " + config.game) + ", " + feed.partners().size() + " creators.";
            }
            catch (ApiException error) {
                throw new IllegalStateException("Minetric refused: " + error.code() + " (" + error.getMessage() + ")");
            }
        });
    }

    public CompletableFuture<EventQueue.Report> flushNow() {
        return onWorker(() -> queue.flush());
    }

    // ---- the API ------------------------------------------------------------------------------------------------

    @Override
    public String version() {
        return version;
    }

    @Override
    public int protocolVersion() {
        return client().map(ApiClient::version).orElse(config.apiVersion);
    }

    @Override
    public String platform() {
        return platform.kind();
    }

    @Override
    public void purchase(Purchase purchase) {
        queue.add(gameFor(purchase.game(), purchase.player()), Events.purchase(purchase, clock.instant()));
    }

    @Override
    public void purchaseStatus(PurchaseStatus status) {
        queue.add(gameFor(status.game(), status.player()), Events.purchaseStatus(status, clock.instant()));
    }

    @Override
    public void milestone(UUID player, String key) {
        milestone(gameFor(null, player), player, key);
    }

    @Override
    public void milestone(String game, UUID player, String key) {
        if (key == null || !key.matches("[A-Za-z0-9][A-Za-z0-9_.:-]{0,63}")) throw new IllegalArgumentException("A milestone's key is letters, digits, _ . : -, at most 64");
        queue.add(game == null ? config.game : game, Events.milestone(game == null ? config.game : game, player, key, clock.instant()));
    }

    @Override
    public void survey(UUID player, String partner) {
        survey(gameFor(null, player), player, partner);
    }

    public void survey(String game, UUID player, String partner) {
        if (partner == null || !partner.matches("[a-z0-9][a-z0-9-]{0,31}")) throw new IllegalArgumentException("A creator's slug is lowercase letters, digits and -");
        queue.add(game, Events.survey(game, player, partner, clock.instant()));
    }

    @Override
    public CompletableFuture<MarkerResult> marker(Marker marker) {
        return onWorker(() -> {
            ApiClient api = client;
            if (api == null) throw new IllegalStateException("No api-key in config.yml");
            return api.marker(marker, marker.game() == null ? config.game : marker.game());
        });
    }

    @Override
    public CompletableFuture<Optional<PlayerState>> player(UUID player) {
        return onWorker(() -> {
            ApiClient api = client;
            if (api == null) throw new IllegalStateException("No api-key in config.yml");
            JsonObject json = api.player(gameFor(null, player), player.toString());
            if (json == null) return Optional.<PlayerState>empty();
            JsonObject source = Json.object(json, "source");
            JsonObject welcome = Json.object(json, "welcome");
            String firstSeen = Json.string(json, "first_seen_at");
            Instant first = null;
            try {
                first = firstSeen == null ? null : Instant.parse(firstSeen);
            }
            catch (RuntimeException ignored) {
                first = null;
            }
            String partner = Json.string(source, "partner");
            String sourceName = Json.string(source, "name");
            PartnerFeed.Reward reward = welcome == null ? null : feed.reward(Json.string(welcome, "partner"));
            return Optional.of(new PlayerState(player, first, Json.string(source, "kind"), sourceName != null ? sourceName : feed.name(partner), partner,
                Json.string(json, "qualification"), Json.string(welcome, "partner"), Json.bool(welcome, "claimed", false), reward == null ? null : reward.name,
                cache.joinedVia(player)));
        });
    }

    @Override
    public Optional<PlayerState> cachedPlayer(UUID player) {
        if (role == Role.PROXY) return Optional.empty();
        cache.activate();
        return cache.get(player);
    }

    @Override
    public CompletableFuture<GiftResult> claimGift(UUID player) {
        return onWorker(() -> gifts.claim(player));
    }

    @Override
    public List<Partner> partners() {
        return feed.partners();
    }

    private Optional<ApiClient> client() {
        return Optional.ofNullable(client);
    }

    private <T> CompletableFuture<T> onWorker(Callable<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            worker.execute(() -> {
                try {
                    future.complete(work.call());
                }
                catch (Exception error) {
                    future.completeExceptionally(error);
                }
            });
        }
        catch (RuntimeException rejected) {
            future.completeExceptionally(new IllegalStateException("Minetric is stopping"));
        }
        return future;
    }
}
