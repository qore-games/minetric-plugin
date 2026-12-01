package com.minetric.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minetric.api.Marker;
import com.minetric.api.MarkerResult;
import com.minetric.core.event.Event;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Minetric's players and claims as a test scripts them: players by id, claim answers in turn. */
public final class ScriptedApi implements ApiClient {

    /** {@code GET /v1/players} answers by player id; missing: unknown_player */
    public final Map<String, JsonObject> players = new HashMap<>();
    /** What each claim answers, in turn: a JsonObject (200) or an ApiException */
    public final Deque<Object> claims = new ArrayDeque<>();
    public final List<String> claimCalls = new ArrayList<>();
    public final List<String> playerCalls = new ArrayList<>();
    public ApiException playerFailure;

    public static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    public static ApiException error(int status, String code) {
        return new ApiException(code, status, code, 0);
    }

    @Override
    public JsonObject player(String game, String playerId) throws ApiException {
        playerCalls.add(playerId);
        if (playerFailure != null) throw playerFailure;
        return players.get(playerId);
    }

    @Override
    public JsonObject claim(String game, String playerId) throws ApiException {
        claimCalls.add(playerId);
        Object next = claims.poll();
        if (next == null) throw new IllegalStateException("no claim answer scripted");
        if (next instanceof ApiException) throw (ApiException) next;
        return (JsonObject) next;
    }

    @Override public int version() { return 1; }
    @Override public int maxBatch() { return 500; }
    @Override public BatchResult sendEvents(String game, List<Event> events) { throw new UnsupportedOperationException(); }
    @Override public Feed partners(String game, String etag) { throw new UnsupportedOperationException(); }
    @Override public MarkerResult marker(Marker marker, String game) { throw new UnsupportedOperationException(); }
}
