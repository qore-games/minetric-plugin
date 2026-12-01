package com.minetric.core.protocol;

import com.google.gson.JsonObject;
import com.minetric.api.Marker;
import com.minetric.core.event.Event;
import com.minetric.core.event.Events;
import com.minetric.core.http.HttpResponse;
import com.minetric.core.http.HttpTransport;
import com.minetric.core.protocol.v1.V1Client;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The v1 client against Minetric's documented answers (docs/api.md). */
class V1ClientTest {

    private static final class Recorder implements HttpTransport {
        final Deque<HttpResponse> answers = new ArrayDeque<>();
        String method;
        String url;
        Map<String, String> headers;
        String body;
        boolean unreachable;

        @Override
        public HttpResponse send(String method, String url, Map<String, String> headers, byte[] body) throws IOException {
            if (unreachable) throw new IOException("Connection refused");
            this.method = method;
            this.url = url;
            this.headers = headers;
            this.body = body == null ? null : new String(body, StandardCharsets.UTF_8);
            return answers.poll();
        }

        void answer(int status, String body, String... headers) {
            Map<String, String> map = new HashMap<>();
            for (int i = 0; i + 1 < headers.length; i += 2) map.put(headers[i], headers[i + 1]);
            answers.add(new HttpResponse(status, map, body.getBytes(StandardCharsets.UTF_8)));
        }
    }

    private final Recorder http = new Recorder();
    private final V1Client client = new V1Client("https://minetric.example/", "mtr_key", "Minetric-Plugin/test", http);

    @Test
    void sendsABatchWithTheKeyAndReadsTheAnswer() throws Exception {
        http.answer(202, "{\"accepted\":1,\"duplicates\":0,\"rejected\":[{\"index\":0,\"error\":{\"code\":\"invalid_data\",\"message\":\"key: bad\"}}]}");
        Event event = Events.milestone("lanternfall", new UUID(0, 1), "tutorial_done", Instant.parse("2026-12-03T10:00:00Z"));
        ApiClient.BatchResult result = client.sendEvents("lanternfall", Collections.singletonList(event));
        assertEquals("POST", http.method);
        assertEquals("https://minetric.example/v1/events", http.url);
        assertEquals("Bearer mtr_key", http.headers.get("Authorization"));
        assertTrue(http.body.startsWith("{\"game\":\"lanternfall\",\"events\":[{\"id\":\"milestone:lanternfall:"));
        assertEquals(1, result.accepted);
        assertEquals("invalid_data", result.rejected.get(0).code);
        assertEquals(0, result.rejected.get(0).index);
    }

    @Test
    void errorsKeepTheirCodeAndRetryAfter() {
        http.answer(429, "{\"error\":{\"code\":\"rate_limited\",\"message\":\"slow down\"}}", "Retry-After", "12");
        ApiException error = assertThrows(ApiException.class, () -> client.sendEvents("", Collections.<Event>emptyList()));
        assertEquals("rate_limited", error.code());
        assertEquals(12, error.retryAfterSeconds());
        assertTrue(error.temporary());
        assertFalse(error.configuration());

        http.answer(404, "{\"error\":{\"code\":\"unknown_game\",\"message\":\"no such game\"}}");
        assertTrue(assertThrows(ApiException.class, () -> client.sendEvents("nope", Collections.<Event>emptyList())).configuration());

        http.answer(502, "<html>Cloudflare</html>");
        assertEquals("unavailable", assertThrows(ApiException.class, () -> client.sendEvents("", Collections.<Event>emptyList())).code());

        http.unreachable = true;
        ApiException none = assertThrows(ApiException.class, () -> client.sendEvents("", Collections.<Event>emptyList()));
        assertEquals("unreachable", none.code());
        assertTrue(none.temporary());
    }

    @Test
    void thePartnerFeedWithItsEtag() throws Exception {
        http.answer(200, "{\"partners\":[]}", "ETag", "\"v1\"");
        ApiClient.Feed feed = client.partners("lanternfall", null);
        assertEquals("\"v1\"", feed.etag());
        assertEquals("https://minetric.example/v1/partners?game=lanternfall", http.url);
        http.answer(304, "");
        assertTrue(client.partners("lanternfall", "\"v1\"").notModified());
        assertEquals("\"v1\"", http.headers.get("If-None-Match"));
    }

    @Test
    void anUnknownPlayerIsNullAndClaimsAnswerTheReward() throws Exception {
        http.answer(404, "{\"error\":{\"code\":\"unknown_player\",\"message\":\"never seen\"}}");
        assertNull(client.player("lanternfall", "069a79f4-44e9-4726-a5be-fca90e38aaf5"));
        assertEquals("https://minetric.example/v1/players/069a79f4-44e9-4726-a5be-fca90e38aaf5?game=lanternfall", http.url);
        http.answer(200, "{\"partner\":\"pixelwren\",\"reward\":{\"id\":\"r1\",\"name\":\"Starter crate\",\"payload\":{\"commands\":[\"give {player} bread\"]}}}");
        JsonObject claim = client.claim("lanternfall", "p");
        assertEquals("pixelwren", claim.get("partner").getAsString());
        assertEquals("{\"game\":\"lanternfall\",\"player\":\"p\"}", http.body);
        http.answer(409, "{\"error\":{\"code\":\"already_claimed\",\"message\":\"claimed\",\"details\":{\"partner\":\"pixelwren\"}}}");
        assertEquals("already_claimed", assertThrows(ApiException.class, () -> client.claim("lanternfall", "p")).code());
    }

    @Test
    void markersSendOnlyWhatIsSet() throws Exception {
        http.answer(200, "{\"id\":\"m1\",\"created\":false}");
        Marker marker = Marker.of(Marker.Kind.EVENT, "Lantern Festival").withId("deploy-1").on(LocalDate.parse("2026-12-03"), LocalDate.parse("2026-12-10"));
        assertFalse(client.marker(marker, "lanternfall").created());
        assertEquals("{\"game\":\"lanternfall\",\"id\":\"deploy-1\",\"kind\":\"event\",\"title\":\"Lantern Festival\",\"starts_on\":\"2026-12-03\",\"ends_on\":\"2026-12-10\"}", http.body);
    }
}
