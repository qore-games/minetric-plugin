package com.minetric.core.proxy;

import com.minetric.core.TestClock;
import com.minetric.core.platform.JoinInfo;
import com.minetric.core.session.SessionTracker;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProxyTrackerTest {

    private static final UUID PLAYER = new UUID(3, 4);
    private final TestClock clock = new TestClock("2026-12-03T20:00:00Z");
    private final List<String> sessions = new ArrayList<>();
    private final List<String> joins = new ArrayList<>();
    private final SessionTracker tracker = new SessionTracker(clock, 300_000, false, (game, player, start, end, active) -> sessions.add(game + " " + start + "→" + end), null);

    private ProxyTracker proxy(ProxyTracker.Mode mode) {
        Map<String, List<String>> servers = new LinkedHashMap<>();
        servers.put("skyreach", Arrays.asList("sky-*"));
        servers.put("lanternfall", Arrays.asList("survival"));
        ProxyTracker proxy = new ProxyTracker(clock, tracker, (game, player, name, info) -> joins.add(game + " " + info.host()), new ServerGames(servers, "lobby"), mode);
        proxy.login(PLAYER, "Notch", new JoinInfo("pixelwren.play.example", "203.0.113.7", true, "vanilla"));
        return proxy;
    }

    @Test
    void aJoinPerServerAndDayAndASessionPerServer() {
        ProxyTracker proxy = proxy(ProxyTracker.Mode.AUTO);
        proxy.connected(PLAYER, "hub-1");
        clock.advance(Duration.ofMinutes(5));
        proxy.connected(PLAYER, "sky-1");
        clock.advance(Duration.ofMinutes(10));
        proxy.connected(PLAYER, "sky-2");
        clock.advance(Duration.ofMinutes(10));
        proxy.connected(PLAYER, "hub-2");
        clock.advance(Duration.ofMinutes(1));
        proxy.disconnected(PLAYER);
        assertEquals(Arrays.asList("lobby pixelwren.play.example", "skyreach pixelwren.play.example"), joins, "the lobby again: no second join today");
        assertEquals(Arrays.asList(
            "lobby 2026-12-03T20:00:00Z→2026-12-03T20:05:00Z",
            "skyreach 2026-12-03T20:05:00Z→2026-12-03T20:25:00Z",
            "lobby 2026-12-03T20:25:00Z→2026-12-03T20:26:00Z"), sessions, "one Skyreach session across its two servers");

        clock.advance(Duration.ofDays(1));
        proxy.login(PLAYER, "Notch", new JoinInfo("play.example", "203.0.113.7", true, null));
        proxy.connected(PLAYER, "hub-1");
        assertEquals("lobby play.example", joins.get(2), "a new day: a join again");
    }

    @Test
    void aBackendRunningMinetricCountsItsOwnSessions() {
        ProxyTracker proxy = proxy(ProxyTracker.Mode.AUTO);
        proxy.connected(PLAYER, "survival");
        clock.advance(Duration.ofMinutes(5));
        // The backend says hello as the player arrives: the proxy's session there is dropped
        proxy.backendManaged("survival");
        clock.advance(Duration.ofMinutes(5));
        proxy.connected(PLAYER, "sky-1");
        clock.advance(Duration.ofMinutes(5));
        proxy.connected(PLAYER, "survival");
        assertEquals("lanternfall", proxy.gameOf(PLAYER));
        clock.advance(Duration.ofMinutes(5));
        proxy.disconnected(PLAYER);
        assertEquals(Arrays.asList("skyreach 2026-12-03T20:10:00Z→2026-12-03T20:15:00Z"), sessions);
    }

    @Test
    void alwaysAndNever() {
        ProxyTracker always = proxy(ProxyTracker.Mode.ALWAYS);
        always.backendManaged("survival");
        always.connected(PLAYER, "survival");
        clock.advance(Duration.ofMinutes(2));
        always.disconnected(PLAYER);
        assertEquals(1, sessions.size());
        ProxyTracker never = proxy(ProxyTracker.Mode.NEVER);
        never.connected(PLAYER, "sky-1");
        clock.advance(Duration.ofMinutes(2));
        never.disconnected(PLAYER);
        assertEquals(1, sessions.size());
    }

    @Test
    void serverPatterns() {
        Map<String, List<String>> servers = new LinkedHashMap<>();
        servers.put("skyreach", Arrays.asList("sky-*", "*-islands"));
        servers.put("lanternfall", Arrays.asList("Survival"));
        ServerGames games = new ServerGames(servers, "");
        assertEquals("skyreach", games.gameFor("SKY-3"));
        assertEquals("skyreach", games.gameFor("eu-islands"));
        assertEquals("lanternfall", games.gameFor("survival"));
        assertEquals("", games.gameFor("survival-2"), "exact unless a * says otherwise");
        assertEquals("", games.gameFor(null));
    }

    @Test
    void bridgeMessagesCarryTheirVersion() {
        BridgeMessage hello = BridgeMessage.decode(BridgeMessage.hello("1.0.0", "lanternfall").encode());
        assertEquals("hello", hello.type());
        assertEquals("lanternfall", hello.game());
        assertEquals(null, BridgeMessage.decode("{\"v\":99,\"type\":\"hello\"}".getBytes()), "a newer version than this one knows: ignored");
        assertEquals(null, BridgeMessage.decode("garbage".getBytes()));
    }
}
