package com.minetric.core.protocol;

import com.google.gson.JsonObject;
import com.minetric.api.MarkerResult;
import com.minetric.api.Marker;
import com.minetric.core.event.Event;

import java.util.List;

/**
 * Minetric's web API as the plugin uses it. One implementation per API version ({@code protocol.v1} for
 * {@code /v1}): a future {@code /v2} gets its own package and the core picks one by the config's
 * {@code api-version}, so servers move when their owner does. Every call blocks: the core calls them from its own
 * thread.
 */
public interface ApiClient {

    /** The API version it speaks. */
    int version();

    /** Sends a batch of events (at most {@link #maxBatch()}) of one game ({@code ""}: the key's). */
    BatchResult sendEvents(String game, List<Event> events) throws ApiException;

    int maxBatch();

    /** The partner feed; {@code etag} the last one read, answered {@link Feed#notModified()} when unchanged. */
    Feed partners(String game, String etag) throws ApiException;

    /** A player's state ({@code GET /v1/players/{id}}), or null for a player Minetric hasn't seen. */
    JsonObject player(String game, String playerId) throws ApiException;

    /** Claims a player's welcome gift: the reward to give, {@code already_claimed} and {@code no_welcome} as errors. */
    JsonObject claim(String game, String playerId) throws ApiException;

    MarkerResult marker(Marker marker, String game) throws ApiException;

    /** What a batch became: how many were taken, already known, refused one by one (with why, by index). */
    final class BatchResult {
        public final int accepted;
        public final int duplicates;
        public final List<Rejected> rejected;

        public BatchResult(int accepted, int duplicates, List<Rejected> rejected) {
            this.accepted = accepted;
            this.duplicates = duplicates;
            this.rejected = rejected;
        }
    }

    final class Rejected {
        public final int index;
        public final String code;
        public final String message;

        public Rejected(int index, String code, String message) {
            this.index = index;
            this.code = code;
            this.message = message;
        }
    }

    /** The partner feed's answer: its body and ETag, or not modified. */
    final class Feed {
        private final JsonObject body;
        private final String etag;

        public Feed(JsonObject body, String etag) {
            this.body = body;
            this.etag = etag;
        }

        public static Feed unchanged(String etag) {
            return new Feed(null, etag);
        }

        public boolean notModified() { return body == null; }
        public JsonObject body() { return body; }
        public String etag() { return etag; }
    }
}
