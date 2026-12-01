package com.minetric.core.proxy;

import com.google.gson.JsonObject;
import com.minetric.core.util.Json;

import java.nio.charset.StandardCharsets;

/**
 * What a game server tells its proxy over plugin messaging (channel {@link #CHANNEL}): "I run Minetric and count
 * sessions here", so the proxy doesn't count them twice. JSON with its own version ({@code v}): a proxy reads the
 * versions it knows and ignores newer ones, so servers and proxies can be updated in any order.
 */
public final class BridgeMessage {

    public static final String CHANNEL = "minetric:bridge";
    public static final int VERSION = 1;

    private final int version;
    private final String type;
    private final String plugin;
    private final String game;

    public BridgeMessage(int version, String type, String plugin, String game) {
        this.version = version;
        this.type = type;
        this.plugin = plugin;
        this.game = game;
    }

    /** A game server announcing itself. */
    public static BridgeMessage hello(String pluginVersion, String game) {
        return new BridgeMessage(VERSION, "hello", pluginVersion, game);
    }

    public byte[] encode() {
        JsonObject json = new JsonObject();
        json.addProperty("v", version);
        json.addProperty("type", type);
        json.addProperty("plugin", plugin);
        if (game != null) json.addProperty("game", game);
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** A message, or null when it isn't one this version understands. */
    public static BridgeMessage decode(byte[] data) {
        JsonObject json = Json.object(data);
        if (json == null) return null;
        int version = (int) Json.number(json, "v", 0);
        String type = Json.string(json, "type");
        if (version < 1 || version > VERSION || type == null) return null;
        return new BridgeMessage(version, type, Json.string(json, "plugin"), Json.string(json, "game"));
    }

    public int version() { return version; }
    public String type() { return type; }
    public String plugin() { return plugin; }
    public String game() { return game; }
    public boolean isHello() { return "hello".equals(type); }
}
