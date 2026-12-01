package com.minetric.core.session;

import com.minetric.core.TestClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class SessionTrackerTest {

    @TempDir
    Path folder;

    private static final UUID PLAYER = new UUID(1, 2);
    private final TestClock clock = new TestClock("2026-12-03T20:00:00Z");
    private final List<String> sent = new ArrayList<>();
    private final SessionTracker.Sink sink = (game, player, start, end, active) -> sent.add(game + " " + start + " " + end + " " + active);

    private SessionTracker tracker(boolean countActivity) {
        return new SessionTracker(clock, 300_000, countActivity, sink, folder.resolve("sessions.json"));
    }

    /** Ten minutes active (moving every minute), then idle: AFK after five minutes without anything */
    @Test
    void countsActiveTimeUntilAfk() {
        SessionTracker sessions = tracker(true);
        sessions.start(PLAYER, "lanternfall");
        for (int minute = 0; minute < 10; minute++) {
            clock.advanceSeconds(60);
            sessions.activity(PLAYER);
            sessions.sample();
        }
        clock.advanceSeconds(20 * 60);
        sessions.sample();
        sessions.end(PLAYER);
        // Active: 10 minutes of moving, then 5 more until AFK; idle the last 15
        assertEquals("lanternfall 2026-12-03T20:00:00Z 2026-12-03T20:30:00Z 900", sent.get(0));
        assertFalse(sessions.isOpen(PLAYER));
    }

    @Test
    void aSessionIsCutAtMidnightUtc() {
        clock.advanceSeconds(3 * 3600 + 50 * 60);
        SessionTracker sessions = tracker(true);
        sessions.start(PLAYER, "lanternfall");
        for (int i = 0; i < 30; i++) {
            clock.advanceSeconds(60);
            sessions.activity(PLAYER);
            sessions.sample();
        }
        sessions.end(PLAYER);
        assertEquals("lanternfall 2026-12-03T23:50:00Z 2026-12-04T00:00:00Z 600", sent.get(0));
        assertEquals("lanternfall 2026-12-04T00:00:00Z 2026-12-04T00:20:00Z 1200", sent.get(1));
    }

    @Test
    void aProxyCountsTheWholeSession() {
        SessionTracker sessions = tracker(false);
        sessions.start(PLAYER, "lanternfall");
        clock.advanceSeconds(3600);
        sessions.sample();
        sessions.end(PLAYER);
        assertEquals("lanternfall 2026-12-03T20:00:00Z 2026-12-03T21:00:00Z null", sent.get(0));
    }

    @Test
    void aSecondStartEndsTheFirstAndTinySessionsAreDropped() {
        SessionTracker sessions = tracker(true);
        sessions.start(PLAYER, "lanternfall");
        sessions.start(PLAYER, "skyreach");
        assertEquals(0, sent.size(), "under a second: not sent");
        assertEquals("skyreach", sessions.game(PLAYER));
        sessions.discard(PLAYER);
        assertNull(sessions.game(PLAYER));
    }

    @Test
    void aCrashLosesOnlyTheTimeSinceTheLastCheckpoint() throws Exception {
        SessionTracker before = tracker(true);
        before.start(PLAYER, "lanternfall");
        for (int i = 0; i < 5; i++) {
            clock.advanceSeconds(60);
            before.activity(PLAYER);
        }
        before.checkpoint();
        clock.advanceSeconds(600);
        // The server died here; the next start sends what the checkpoint holds
        SessionTracker after = tracker(true);
        assertEquals(1, after.recover());
        assertEquals("lanternfall 2026-12-03T20:00:00Z 2026-12-03T20:05:00Z 300", sent.get(0));
        assertEquals(0, after.recover(), "once");
        assertEquals(Instant.parse("2026-12-03T20:15:00Z"), clock.instant());
    }

    @Test
    void aCleanStopLeavesNothingToRecover() throws Exception {
        SessionTracker before = tracker(true);
        before.start(PLAYER, "lanternfall");
        clock.advanceSeconds(120);
        before.checkpoint();
        clock.advanceSeconds(60);
        before.endAll();
        assertEquals(1, sent.size());
        assertEquals(0, tracker(true).recover(), "its sessions were sent at the stop");
    }
}
