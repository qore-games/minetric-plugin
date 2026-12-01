package com.minetric.core.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** JSON in and out (Gson, moved under com.minetric.lib in the plugin's jars), and safe reads of answers. */
public final class Json {

    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private Json() {
    }

    public static byte[] bytes(JsonElement element) {
        return GSON.toJson(element).getBytes(StandardCharsets.UTF_8);
    }

    /** An object parsed from bytes, or null when they aren't one. */
    public static JsonObject object(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            JsonElement element = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        }
        catch (RuntimeException error) {
            return null;
        }
    }

    public static JsonObject object(JsonObject parent, String key) {
        JsonElement value = parent == null ? null : parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    public static JsonArray array(JsonObject parent, String key) {
        JsonElement value = parent == null ? null : parent.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : null;
    }

    public static String string(JsonObject parent, String key) {
        JsonElement value = parent == null ? null : parent.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    public static long number(JsonObject parent, String key, long fallback) {
        JsonElement value = parent == null ? null : parent.get(key);
        try {
            return value != null && value.isJsonPrimitive() ? value.getAsLong() : fallback;
        }
        catch (NumberFormatException error) {
            return fallback;
        }
    }

    public static boolean bool(JsonObject parent, String key, boolean fallback) {
        JsonElement value = parent == null ? null : parent.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : fallback;
    }

    /** The strings of an array, others skipped; empty for anything else. */
    public static List<String> strings(JsonElement array) {
        if (array == null || !array.isJsonArray()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (JsonElement item : array.getAsJsonArray()) if (item.isJsonPrimitive()) out.add(item.getAsString());
        return out;
    }
}
