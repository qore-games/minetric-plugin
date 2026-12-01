package com.minetric.core.event;

import com.google.gson.JsonObject;
import com.minetric.api.Purchase;
import com.minetric.api.PurchaseStatus;
import com.minetric.core.platform.JoinInfo;
import com.minetric.core.util.Text;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * The events the plugin sends, with ids that make a repeat harmless (docs/api.md, Minetric's `POST /v1/events`):
 * <ul>
 * <li>{@code join:<game>:<player>:<day>}: a join a day and server at most (the first creates and attributes the
 * player, later ones count the day's activity);</li>
 * <li>{@code session:<game>:<player>:<start ms>};</li>
 * <li>{@code milestone:<game>:<player>:<key>}, {@code survey:<game>:<player>};</li>
 * <li>{@code purchase:<provider>:<transaction>:<line>} and {@code purchase-status:…:<status>}, the ids Minetric's own
 * integrations use, so the plugin and a webhook naming the same line make one sale.</li>
 * </ul>
 * {@code <game>} is the server's slug, {@code _} for the key's own.
 */
public final class Events {

    private Events() {
    }

    private static String slot(String game) {
        return game == null || game.isEmpty() ? "_" : game;
    }

    public static Event joined(String game, UUID player, String name, JoinInfo info, Instant at) {
        JsonObject data = new JsonObject();
        data.addProperty("host", info.host());
        data.addProperty("ip", info.ip());
        data.addProperty("auth", info.auth());
        if (!Text.isBlank(info.client())) data.addProperty("client", info.client().length() > 64 ? info.client().substring(0, 64) : info.client());
        String day = at.atOffset(ZoneOffset.UTC).toLocalDate().toString();
        return new Event(Text.eventId("join:" + slot(game) + ":" + player + ":" + day), "player.joined", at, player.toString(), name, data);
    }

    /** @param activeSeconds null when activity wasn't measured (a proxy): the whole session counts */
    public static Event session(String game, UUID player, Instant start, Instant end, Long activeSeconds) {
        JsonObject data = new JsonObject();
        data.addProperty("started_at", start.toString());
        data.addProperty("ended_at", end.toString());
        if (activeSeconds != null) data.addProperty("active_seconds", activeSeconds);
        return new Event(Text.eventId("session:" + slot(game) + ":" + player + ":" + start.toEpochMilli()), "player.session", end, player.toString(), null, data);
    }

    public static Event milestone(String game, UUID player, String key, Instant at) {
        JsonObject data = new JsonObject();
        data.addProperty("key", key);
        return new Event(Text.eventId("milestone:" + slot(game) + ":" + player + ":" + key), "player.milestone", at, player.toString(), null, data);
    }

    public static Event survey(String game, UUID player, String partner, Instant at) {
        JsonObject data = new JsonObject();
        data.addProperty("partner", partner);
        return new Event(Text.eventId("survey:" + slot(game) + ":" + player), "player.survey", at, player.toString(), null, data);
    }

    public static Event purchase(Purchase purchase, Instant now) {
        JsonObject data = new JsonObject();
        data.addProperty("provider", purchase.provider());
        data.addProperty("transaction", purchase.transaction());
        data.addProperty("line", purchase.line());
        JsonObject product = new JsonObject();
        product.addProperty("id", purchase.productId());
        if (purchase.productName() != null) product.addProperty("name", purchase.productName());
        if (purchase.category() != null) product.addProperty("category", purchase.category());
        data.add("product", product);
        data.addProperty("gross", purchase.gross());
        data.addProperty("tax", purchase.tax());
        data.addProperty("currency", purchase.currency());
        if (purchase.premium()) data.addProperty("premium", true);
        if (purchase.code() != null) data.addProperty("code", purchase.code());
        Instant at = purchase.at() == null ? now : purchase.at();
        return new Event(Text.eventId("purchase:" + purchase.provider() + ":" + purchase.transaction() + ":" + purchase.line()),
            "purchase", at, purchase.player().toString(), purchase.playerName(), data);
    }

    public static Event purchaseStatus(PurchaseStatus status, Instant now) {
        JsonObject data = new JsonObject();
        data.addProperty("provider", status.provider());
        data.addProperty("transaction", status.transaction());
        data.addProperty("line", status.line());
        data.addProperty("status", status.status().wire());
        Instant at = status.at() == null ? now : status.at();
        return new Event(Text.eventId("purchase-status:" + status.provider() + ":" + status.transaction() + ":" + status.line() + ":" + status.status().wire()),
            "purchase.status", at, status.player().toString(), null, data);
    }
}
