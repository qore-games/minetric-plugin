package com.minetric.core.queue;

import com.minetric.core.TestClock;
import com.minetric.core.TestLog;
import com.minetric.core.event.Event;
import com.minetric.core.event.Events;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventQueueTest {

    @TempDir
    Path folder;

    private final TestClock clock = new TestClock("2026-12-03T12:00:00Z");
    private final TestLog log = new TestLog();
    private final FakeApi api = new FakeApi();
    private final List<Long> waits = new ArrayList<>();

    private EventQueue queue(ApiClient client) {
        return new EventQueue(() -> client, new Spool(folder.resolve("spool"), clock), log, clock, waits::add);
    }

    private static Event milestone(int n) {
        return Events.milestone("lanternfall", new UUID(0, n), "m" + n, java.time.Instant.parse("2026-12-03T11:00:00Z"));
    }

    @Test
    void batchesPerServerAtTheApisSize() {
        EventQueue queue = queue(api);
        api.maxBatch = 2;
        for (int i = 0; i < 5; i++) queue.add("lanternfall", milestone(i));
        queue.add("skyreach", milestone(9));
        EventQueue.Report report = queue.flush();
        assertEquals(6, report.accepted);
        assertEquals(4, api.batches.size());
        assertEquals(java.util.Arrays.asList(2, 2, 1, 1), sizes());
        assertEquals(java.util.Arrays.asList("lanternfall", "lanternfall", "lanternfall", "skyreach"), api.games);
        assertEquals(0, queue.queued());
    }

    @Test
    void retriesATemporaryFailureThenSpoolsIt() {
        EventQueue queue = queue(api);
        api.failures.add(new ApiException("unavailable", 503, "down", 4));
        queue.add("lanternfall", milestone(1));
        assertEquals(1, queue.flush().accepted, "the second attempt goes through");
        assertEquals(Collections.singletonList(4000L), waits, "Retry-After is followed");

        for (int i = 0; i < 3; i++) api.failures.add(ApiException.unreachable("timeout"));
        queue.add("lanternfall", milestone(2));
        EventQueue.Report report = queue.flush();
        assertEquals(1, report.spooled);
        assertEquals(java.util.Arrays.asList(4000L, 1000L, 2000L), waits, "then backoff");
        assertEquals(1, queue.spool().size());

        // Minetric is back: the spool goes first, then what is queued
        queue.add("lanternfall", milestone(3));
        queue.flush();
        assertEquals("m2", api.batches.get(1).get(0).data().get("key").getAsString());
        assertEquals("m3", api.batches.get(2).get(0).data().get("key").getAsString());
        assertEquals(0, queue.spool().size());
    }

    @Test
    void aKeyThatDoesntWorkPausesAndKeepsEverything() {
        EventQueue queue = queue(api);
        api.failures.add(new ApiException("invalid_api_key", 401, "revoked", 0));
        queue.add("lanternfall", milestone(1));
        queue.add("lanternfall", milestone(2));
        EventQueue.Report report = queue.flush();
        assertEquals(2, report.spooled);
        assertNotNull(queue.paused());
        assertTrue(log.has("ERROR", "/minetric reload"));

        queue.add("lanternfall", milestone(3));
        assertEquals(0, queue.flush().accepted, "paused: nothing is tried");
        clock.advance(Duration.ofMinutes(6));
        assertEquals(3, queue.flush().accepted, "after the pause, all of it");
        assertNull(queue.paused());
    }

    /** config.yml as it reads now: the servers it names, the one it falls back to */
    private EventQueue queue(java.util.Set<String> named, String fallback) {
        EventQueue.Games games = new EventQueue.Games() {
            @Override
            public boolean named(String game) {
                return named.contains(game);
            }

            @Override
            public String fallback() {
                return fallback;
            }
        };
        return new EventQueue(() -> api, games, new Spool(folder.resolve("spool"), clock), log, clock, waits::add);
    }

    @Test
    void eventsSpooledForASlugFixedSinceGoToTheServerConfigNamesNow() throws Exception {
        // Kept while config.yml said "lanternfal", a server Minetric doesn't have
        Spool spool = new Spool(folder.resolve("spool"), clock);
        spool.save("lanternfal", java.util.Arrays.asList(milestone(1), milestone(2)));
        api.unknownGames.add("lanternfal");
        EventQueue queue = queue(Collections.singleton("lanternfall"), "lanternfall");
        queue.add("lanternfall", milestone(3));
        EventQueue.Report report = queue.flush();
        assertEquals(3, report.accepted);
        assertEquals(java.util.Arrays.asList("lanternfall", "lanternfall"), api.games);
        assertEquals(0, queue.spool().size());
        assertNull(queue.paused(), "nothing to fix: never paused");
        assertTrue(log.has("WARN", "\"lanternfal\""));
    }

    @Test
    void aServerMinetricDoesntKnowNeverHoldsTheRestBack() throws Exception {
        // Several servers named: nothing to send its events to, so they wait, and everything else goes
        EventQueue queue = queue(new java.util.HashSet<>(java.util.Arrays.asList("lanternfall", "skyreach")), null);
        queue.spool().save("old-name", Collections.singletonList(milestone(1)));
        api.unknownGames.add("old-name");
        api.unknownGames.add("skyblock");
        queue.add("lanternfall", milestone(2));
        queue.add("skyblock", milestone(3));
        queue.add("skyreach", milestone(4));
        EventQueue.Report report = queue.flush();
        assertEquals(2, report.accepted);
        assertEquals(java.util.Arrays.asList("lanternfall", "skyreach"), api.games);
        assertNull(queue.paused());
        assertEquals(2, queue.spool().size(), "the unknown servers' events wait in the spool");
        assertTrue(log.has("ERROR", "\"old-name\""));
        assertTrue(log.has("ERROR", "\"skyblock\""));
        // The next flush sends what came since, past them
        queue.add("lanternfall", milestone(5));
        assertEquals(1, queue.flush().accepted);
        // A server config.yml names that Minetric refuses is still the config's to fix: sending pauses
        api.unknownGames.add("lanternfall");
        queue.add("lanternfall", milestone(6));
        queue.flush();
        assertNotNull(queue.paused());
    }

    @Test
    void aBatchTooLargeIsSplitAndRefusedEventsAreLogged() {
        EventQueue queue = queue(api);
        api.failures.add(new ApiException("payload_too_large", 413, "too large", 0));
        for (int i = 0; i < 4; i++) queue.add("lanternfall", milestone(i));
        api.rejectNext = Collections.singletonList(new ApiClient.Rejected(1, "invalid_data", "key: bad"));
        EventQueue.Report report = queue.flush();
        assertEquals(java.util.Arrays.asList(2, 2), sizes());
        assertEquals(1, report.rejected);
        assertEquals(3, report.accepted);
        assertTrue(log.has("WARN", "invalid_data"));
    }

    @Test
    void aMalformedBatchIsDroppedNotRetried() {
        EventQueue queue = queue(api);
        api.failures.add(new ApiException("invalid_request", 400, "events: expected array", 0));
        queue.add("lanternfall", milestone(1));
        EventQueue.Report report = queue.flush();
        assertEquals(1, report.dropped);
        assertEquals(0, queue.spool().size());
        assertTrue(waits.isEmpty());
    }

    @Test
    void closingSpoolsWhatCannotBeSent() {
        EventQueue noKey = queue(null);
        noKey.add("lanternfall", milestone(1));
        EventQueue.Report report = noKey.close(clock.millis() + 10_000);
        assertEquals(1, report.spooled);
        assertEquals(1, noKey.spool().size());
    }

    @Test
    void theSpoolExpiresAndSetsBadFilesAside() throws Exception {
        Spool spool = new Spool(folder.resolve("spool"), clock);
        spool.save("lanternfall", Collections.singletonList(milestone(1)));
        clock.advance(Duration.ofDays(8));
        spool.save("lanternfall", Collections.singletonList(milestone(2)));
        assertEquals(1, spool.expire(Duration.ofDays(7)));
        assertEquals(1, spool.size());
        Files.write(folder.resolve("spool").resolve("0000000000000001-000001.json"), "not json".getBytes());
        assertNull(spool.read(folder.resolve("spool").resolve("0000000000000001-000001.json")));
        assertTrue(Files.exists(folder.resolve("spool").resolve("0000000000000001-000001.json.bad")));
    }

    private List<Integer> sizes() {
        List<Integer> out = new ArrayList<>();
        for (List<Event> batch : api.batches) out.add(batch.size());
        return out;
    }
    @Test
    void aFailingMinetricAtShutdownLosesNothingAndWaitsForNothing() {
        EventQueue queue = queue(api);
        api.failures.add(new ApiException("unavailable", 503, "down", 0));
        queue.add("lanternfall", milestone(1));
        queue.add("skyreach", milestone(2));
        EventQueue.Report report = queue.close(clock.millis() + 10_000);
        assertEquals(2, report.spooled, "on disk before anything is sent");
        assertEquals(0, report.accepted);
        assertTrue(waits.isEmpty(), "no waiting between tries at shutdown");
        assertEquals(2, queue.spool().size(), "kept for the next start");

        EventQueue next = queue(api);
        assertEquals(2, next.close(clock.millis() + 10_000).accepted, "the next run sends them");
        assertEquals(0, next.spool().size());
    }

    @Test
    void atShutdownNothingIsSentPastTheDeadline() {
        EventQueue queue = queue(api);
        queue.add("lanternfall", milestone(1));
        EventQueue.Report report = queue.close(clock.millis());
        assertEquals(0, report.accepted);
        assertEquals(1, queue.spool().size());
    }
}
