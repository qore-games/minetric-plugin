package com.minetric.core.protocol.v1;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.minetric.api.Marker;
import com.minetric.api.MarkerResult;
import com.minetric.core.event.Event;
import com.minetric.core.http.HttpResponse;
import com.minetric.core.http.HttpTransport;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import com.minetric.core.util.Json;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minetric's API v1 ({@code /v1}, Minetric's docs/api.md): events, the partner feed, a player's state, claims,
 * markers. Errors are {@code {"error": {"code", "message"}}}; {@code Retry-After} on 429 and 503.
 */
public final class V1Client implements ApiClient {

    public static final int MAX_BATCH = 500;

    private final String base;
    private final String apiKey;
    private final String userAgent;
    private final HttpTransport transport;

    public V1Client(String baseUrl, String apiKey, String userAgent, HttpTransport transport) {
        this.base = baseUrl.replaceAll("/+$", "") + "/v1";
        this.apiKey = apiKey;
        this.userAgent = userAgent;
        this.transport = transport;
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public int maxBatch() {
        return MAX_BATCH;
    }

    @Override
    public BatchResult sendEvents(String game, List<Event> events) throws ApiException {
        JsonObject body = new JsonObject();
        if (!game.isEmpty()) body.addProperty("game", game);
        JsonArray list = new JsonArray();
        for (Event event : events) list.add(event.toJson());
        body.add("events", list);
        HttpResponse response = call("POST", "/events", body, null);
        if (response.status() != 202 && response.status() != 200) throw failure(response);
        JsonObject answer = Json.object(response.body());
        List<Rejected> rejected = new ArrayList<>();
        JsonArray refused = Json.array(answer, "rejected");
        if (refused != null) for (JsonElement item : refused) {
            if (!item.isJsonObject()) continue;
            JsonObject error = Json.object(item.getAsJsonObject(), "error");
            rejected.add(new Rejected((int) Json.number(item.getAsJsonObject(), "index", -1), Json.string(error, "code"), Json.string(error, "message")));
        }
        return new BatchResult((int) Json.number(answer, "accepted", 0), (int) Json.number(answer, "duplicates", 0), rejected);
    }

    @Override
    public Feed partners(String game, String etag) throws ApiException {
        HttpResponse response = call("GET", "/partners" + query("game", game), null, etag);
        if (response.status() == 304) return Feed.unchanged(etag);
        if (response.status() != 200) throw failure(response);
        JsonObject body = Json.object(response.body());
        if (body == null) throw new ApiException("invalid_answer", response.status(), "The partner feed wasn't JSON", 0);
        return new Feed(body, response.header("etag"));
    }

    @Override
    public JsonObject player(String game, String playerId) throws ApiException {
        HttpResponse response = call("GET", "/players/" + encode(playerId) + query("game", game), null, null);
        if (response.status() == 404 && "unknown_player".equals(errorCode(response))) return null;
        if (response.status() != 200) throw failure(response);
        return Json.object(response.body());
    }

    @Override
    public JsonObject claim(String game, String playerId) throws ApiException {
        JsonObject body = new JsonObject();
        if (!game.isEmpty()) body.addProperty("game", game);
        body.addProperty("player", playerId);
        HttpResponse response = call("POST", "/claims", body, null);
        if (response.status() != 200) throw failure(response);
        return Json.object(response.body());
    }

    @Override
    public MarkerResult marker(Marker marker, String game) throws ApiException {
        JsonObject body = new JsonObject();
        if (game != null && !game.isEmpty()) body.addProperty("game", game);
        if (marker.id() != null) body.addProperty("id", marker.id());
        if (marker.kind() != null) body.addProperty("kind", marker.kind().wire());
        body.addProperty("title", marker.title());
        if (marker.note() != null) body.addProperty("note", marker.note());
        if (marker.startsOn() != null) body.addProperty("starts_on", marker.startsOn().toString());
        if (marker.endsOn() != null) body.addProperty("ends_on", marker.endsOn().toString());
        HttpResponse response = call("POST", "/markers", body, null);
        if (response.status() != 200) throw failure(response);
        JsonObject answer = Json.object(response.body());
        return new MarkerResult(Json.string(answer, "id"), Json.bool(answer, "created", true));
    }

    private HttpResponse call(String method, String path, JsonObject body, String etag) throws ApiException {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + apiKey);
        headers.put("User-Agent", userAgent);
        headers.put("Accept", "application/json");
        if (body != null) headers.put("Content-Type", "application/json; charset=utf-8");
        if (etag != null) headers.put("If-None-Match", etag);
        try {
            return transport.send(method, base + path, headers, body == null ? null : Json.bytes(body));
        }
        catch (IOException error) {
            throw ApiException.unreachable(error.getClass().getSimpleName() + (error.getMessage() == null ? "" : ": " + error.getMessage()));
        }
    }

    private static ApiException failure(HttpResponse response) {
        JsonObject error = Json.object(Json.object(response.body()), "error");
        String code = Json.string(error, "code");
        String message = Json.string(error, "message");
        if (code == null) code = response.status() >= 500 ? "unavailable" : "http_" + response.status();
        long retry = 0;
        String header = response.header("retry-after");
        if (header != null) try {
            retry = Long.parseLong(header.trim());
        }
        catch (NumberFormatException ignored) {
            retry = 0;
        }
        return new ApiException(code, response.status(), message == null ? "HTTP " + response.status() : message, retry);
    }

    private static String errorCode(HttpResponse response) {
        return Json.string(Json.object(Json.object(response.body()), "error"), "code");
    }

    private static String query(String name, String value) {
        return value == null || value.isEmpty() ? "" : "?" + name + "=" + encode(value);
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        }
        catch (UnsupportedEncodingException error) {
            throw new IllegalStateException(error);
        }
    }
}
