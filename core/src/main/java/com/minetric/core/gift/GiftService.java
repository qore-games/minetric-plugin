package com.minetric.core.gift;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.minetric.api.GiftResult;
import com.minetric.api.GiftResult.Status;
import com.minetric.api.PlayerState;
import com.minetric.core.partner.PartnerFeed;
import com.minetric.core.platform.OnlinePlayer;
import com.minetric.core.platform.Platform;
import com.minetric.core.platform.PlatformLog;
import com.minetric.core.player.PlayerCache;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import com.minetric.core.util.Files2;
import com.minetric.core.util.Json;
import com.minetric.core.util.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Creators' gifts (Minetric's docs/api.md "POST /v1/claims"). Minetric gives nothing by itself: the server claims a
 * player's gift when it chooses ({@code /minetric claim <player>}, from an NPC, a menu, a command of its own, or by
 * itself at join with {@code gifts.claim-on-join}), and only once Minetric recorded the claim does it run the
 * commands of {@code gifts.commands}. A claim Minetric refused or couldn't answer runs nothing and can be tried again.
 *
 * <p>A claim whose answer was lost may still have been recorded: it is remembered ({@code gifts.json}), and the next
 * claim, answered {@code already_claimed}, runs the commands then. Runs on the core's thread.</p>
 */
public final class GiftService {

    private final Platform platform;
    private final PlatformLog log;
    private final Supplier<ApiClient> client;
    private final Function<UUID, String> gameOf;
    private final PartnerFeed feed;
    private final PlayerCache cache;
    private final Runnable flush;
    private final Path stateFile;
    /** Players whose claim got no answer: Minetric may have recorded it */
    private final Set<UUID> uncertain = ConcurrentHashMap.newKeySet();
    private volatile Settings settings;

    /** What the config says about gifts. */
    public static final class Settings {
        public final List<String> commands;
        public final boolean claimOnJoin;

        public Settings(List<String> commands, boolean claimOnJoin) {
            List<String> list = new ArrayList<>();
            for (String command : commands) {
                String line = command.trim();
                if (line.startsWith("/")) line = line.substring(1);
                if (!line.isEmpty()) list.add(line);
            }
            this.commands = Collections.unmodifiableList(list);
            this.claimOnJoin = claimOnJoin;
        }
    }

    /**
     * @param gameOf the Minetric server a player's claim is for (a proxy: the one of the backend they are on)
     * @param flush  sends the queued events now (a player Minetric doesn't know yet may be in them)
     */
    public GiftService(Platform platform, Supplier<ApiClient> client, Function<UUID, String> gameOf, PartnerFeed feed, PlayerCache cache, Runnable flush,
                       Path stateFile, Settings settings) {
        this.platform = platform;
        this.log = platform.log();
        this.client = client;
        this.gameOf = gameOf;
        this.feed = feed;
        this.cache = cache;
        this.flush = flush;
        this.stateFile = stateFile;
        this.settings = settings;
        load();
    }

    public void settings(Settings settings) {
        this.settings = settings;
    }

    public Settings settings() {
        return settings;
    }

    /** Claims a player's gift and, once Minetric recorded it, runs the gift's commands. The core's thread. */
    public GiftResult claim(UUID player) {
        OnlinePlayer online = platform.player(player);
        if (online == null) return failed("The player isn't online here.");
        ApiClient api = client.get();
        if (api == null) return failed("No api-key in config.yml.");
        Settings current = settings;
        if (!Text.safeName(online.name())) {
            for (String command : current.commands) {
                if (command.contains("{player}")) return failed(online.name() + "'s name can't go in a command safely: use {uuid} in gifts.commands.");
            }
        }
        String game = gameOf.apply(player);
        JsonObject answer;
        try {
            answer = claimOnce(api, game, player, true);
        }
        catch (ApiException error) {
            return refused(api, game, error, online);
        }
        if (uncertain.remove(player)) save();
        JsonObject reward = Json.object(answer, "reward");
        return give(online, Json.string(answer, "partner"), Json.string(reward, "id"), Json.string(reward, "name"), current);
    }

    /** One claim; a player Minetric doesn't know yet gets the queue sent first, then a second try. */
    private JsonObject claimOnce(ApiClient api, String game, UUID player, boolean mayFlush) throws ApiException {
        try {
            return api.claim(game, player.toString());
        }
        catch (ApiException error) {
            if (!mayFlush || !"unknown_player".equals(error.code())) throw error;
            flush.run();
            return claimOnce(api, game, player, false);
        }
    }

    private GiftResult refused(ApiClient api, String game, ApiException error, OnlinePlayer online) {
        UUID id = online.id();
        String code = error.code();
        if ("already_claimed".equals(code)) {
            cache.claimed(id);
            if (!uncertain.remove(id)) return new GiftResult(Status.ALREADY_CLAIMED, partnerOf(id), null, null, null);
            // This server's own claim, whose answer was lost: give it now, the gift of the creator Minetric names
            save();
            String partner = partnerOf(id);
            if (partner == null) partner = askPartner(api, game, id);
            PartnerFeed.Reward reward = feed.reward(partner);
            return give(online, partner, reward == null ? null : reward.id, reward == null ? null : reward.name, settings);
        }
        if ("no_welcome".equals(code)) return new GiftResult(Status.NO_GIFT, partnerOf(id), null, null, null);
        if ("unknown_player".equals(code)) return new GiftResult(Status.UNKNOWN_PLAYER, null, null, null, "Minetric doesn't know " + online.name() + " yet: their join is on its way.");
        if (error.status() == 0 || error.status() >= 500) {
            // No answer, or Minetric failed along the way: it may have recorded the claim
            uncertain.add(id);
            save();
        }
        return failed("Minetric: " + code + " (" + error.getMessage() + ")");
    }

    private GiftResult give(OnlinePlayer online, String partner, String rewardId, String rewardName, Settings current) {
        cache.claimed(online.id());
        Map<String, String> values = new LinkedHashMap<>();
        values.put("player", online.name());
        values.put("uuid", online.id().toString());
        values.put("creator_id", partner == null ? "" : partner);
        values.put("creator", plain(feed.name(partner)));
        values.put("reward_id", rewardId == null ? "" : rewardId);
        values.put("reward", plain(rewardName));
        List<String> commands = new ArrayList<>();
        for (String command : current.commands) commands.add(Text.fill(command, values));
        // PlaceholderAPI's %…% after ours: what came from the studio holds no % to expand (plain)
        platform.runConsoleCommands(commands, online.id());
        log.info("Claimed " + online.name() + "'s gift from " + (partner == null ? "their creator" : feed.name(partner)) + (rewardName == null ? "" : " (" + rewardName + ")")
            + (current.commands.isEmpty() ? "; gifts.commands is empty, so nothing ran" : ", ran " + current.commands.size() + (current.commands.size() == 1 ? " command" : " commands")));
        return new GiftResult(Status.CLAIMED, partner, rewardId, rewardName, null);
    }

    /** The creator whose gift it is, as the cache knows it, or null. */
    private String partnerOf(UUID id) {
        Optional<PlayerState> state = cache.get(id);
        return state.map(PlayerState::giftPartner).orElse(state.map(PlayerState::partner).orElse(null));
    }

    /** The same asked from Minetric, else the creator of the address the player typed. */
    private String askPartner(ApiClient api, String game, UUID id) {
        try {
            JsonObject state = api.player(game, id.toString());
            String partner = Json.string(Json.object(state, "welcome"), "partner");
            if (partner == null) partner = Json.string(Json.object(state, "source"), "partner");
            return partner != null ? partner : cache.joinedVia(id);
        }
        catch (ApiException unread) {
            return cache.joinedVia(id);
        }
    }

    private static GiftResult failed(String why) {
        return new GiftResult(Status.FAILED, null, null, null, why);
    }

    /**
     * Studio text put in a command: no colour codes, quotes, backslashes nor line breaks to break out of it, and no
     * {@code %} for PlaceholderAPI to expand.
     */
    static String plain(String text) {
        if (text == null) return "";
        return text.replaceAll("\\u00a7.?", "").replaceAll("[\"\\\\\\r\\n\\t%]", "").trim();
    }

    private void load() {
        if (stateFile == null || !Files.isRegularFile(stateFile)) return;
        try {
            JsonObject state = Json.object(Files.readAllBytes(stateFile));
            for (String id : Json.strings(state == null ? null : state.get("uncertain_claims"))) {
                try {
                    uncertain.add(UUID.fromString(id));
                }
                catch (IllegalArgumentException ignored) {
                    // a damaged entry
                }
            }
        }
        catch (IOException error) {
            log.warn("Could not read " + stateFile.getFileName() + ": " + error.getMessage());
        }
    }

    private void save() {
        if (stateFile == null) return;
        JsonObject state = new JsonObject();
        JsonArray ids = new JsonArray();
        for (UUID id : uncertain) ids.add(id.toString());
        state.add("uncertain_claims", ids);
        try {
            Files2.writeAtomically(stateFile, Json.bytes(state), false);
        }
        catch (IOException error) {
            log.warn("Could not write " + stateFile.getFileName() + ": " + error.getMessage());
        }
    }
}
