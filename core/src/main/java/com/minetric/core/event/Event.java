package com.minetric.core.event;

import com.google.gson.JsonObject;
import com.minetric.core.util.Json;

import java.time.Instant;

/**
 * One event as {@code POST /v1/events} takes it: its id (the same event sent twice is taken once), its type, when it
 * happened, the player, its data. Immutable; kept as JSON in the spool.
 */
public final class Event {

    private final String id;
    private final String type;
    private final Instant at;
    private final String playerId;
    private final String playerName;
    private final JsonObject data;

    public Event(String id, String type, Instant at, String playerId, String playerName, JsonObject data) {
        this.id = id;
        this.type = type;
        this.at = at;
        this.playerId = playerId;
        this.playerName = playerName;
        this.data = data;
    }

    public String id() { return id; }
    public String type() { return type; }
    public Instant at() { return at; }
    public String playerId() { return playerId; }
    public String playerName() { return playerName; }
    public JsonObject data() { return data.deepCopy(); }

    public JsonObject toJson() {
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("type", type);
        out.addProperty("at", at.toString());
        JsonObject player = new JsonObject();
        player.addProperty("id", playerId);
        if (playerName != null) player.addProperty("name", playerName);
        out.add("player", player);
        out.add("data", data.deepCopy());
        return out;
    }

    /** An event read back from {@link #toJson()}, or null when it isn't one. */
    public static Event fromJson(JsonObject json) {
        JsonObject player = Json.object(json, "player");
        JsonObject data = Json.object(json, "data");
        String id = Json.string(json, "id");
        String type = Json.string(json, "type");
        String at = Json.string(json, "at");
        String playerId = Json.string(player, "id");
        if (id == null || type == null || at == null || playerId == null || data == null) return null;
        try {
            return new Event(id, type, Instant.parse(at), playerId, Json.string(player, "name"), data);
        }
        catch (RuntimeException error) {
            return null;
        }
    }
}
