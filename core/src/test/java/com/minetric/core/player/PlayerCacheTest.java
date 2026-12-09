package com.minetric.core.player;

import com.minetric.api.PlayerState;
import com.minetric.core.ScriptedApi;
import com.minetric.core.TestClock;
import com.minetric.core.TestLog;
import com.minetric.core.partner.PartnerFeed;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerCacheTest {

    private static final UUID ALEX = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
    private static final String FEED = "{\"partners\":["
        + "{\"slug\":\"pixelwren\",\"name\":\"Pixelwren\",\"code\":\"WREN10\",\"hosts\":[\"pixelwren.play.example\"],"
        + "\"welcome\":{\"reward\":{\"id\":\"r1\",\"name\":\"Starter crate\",\"payload\":{}}}},"
        + "{\"slug\":\"juno\",\"name\":\"Juno\",\"hosts\":[\"juno.play.example\"],\"welcome\":null}]}";

    private final TestClock clock = new TestClock("2026-12-01T10:00:00Z");
    private final ScriptedApi api = new ScriptedApi();
    private final PartnerFeed feed = new PartnerFeed();
    private final List<UUID> ready = new ArrayList<>();
    private PlayerCache cache;
    private Placeholders placeholders;

    @BeforeEach
    void setUp() {
        feed.apply(ScriptedApi.json(FEED));
        cache = new PlayerCache(clock, () -> api, () -> "lanternfall", feed, new TestLog());
        cache.onGiftReady(ready::add);
        placeholders = new Placeholders(cache, feed);
    }

    private String value(String name) {
        return placeholders.resolve(ALEX, name, "yes", "no");
    }

    @Test
    void readsNothingUntilSomethingAsks() {
        cache.joined(ALEX, "play.example");
        cache.tick();
        assertTrue(api.playerCalls.isEmpty(), "no placeholder, no API user: Minetric isn't asked");
        assertEquals("", value("creator"));
        cache.tick();
        assertEquals(1, api.playerCalls.size(), "a placeholder asked once: players are read from then on");
    }

    @Test
    void aNewPlayerShowsTheCreatorOfTheAddressTheyTyped() {
        cache.activate();
        cache.joined(ALEX, "PixelWren.Play.Example.:25565");
        cache.tick();
        assertEquals("Pixelwren", value("creator"), "Minetric doesn't know them yet: their first join, this address, decides");
        assertEquals("pixelwren", value("creator_id"));
        assertEquals("WREN10", value("creator_code"));
        assertEquals("Pixelwren", value("joined_via"));
        assertEquals("pixelwren.play.example", value("address"));
        assertEquals("yes", value("has_gift"));
        assertEquals("Starter crate", value("gift"));

        clock.advanceSeconds(5);
        cache.tick();
        assertEquals(1, api.playerCalls.size(), "read again 10 s later, not before");
        clock.advanceSeconds(5);
        cache.tick();
        assertEquals(2, api.playerCalls.size());

        clock.advanceSeconds(2);
        cache.eventsSent();
        cache.tick();
        assertEquals(3, api.playerCalls.size(), "the queue sent their join: read again at once");
    }

    @Test
    void whatMinetricSaysWinsOverTheAddress() {
        api.players.put(ALEX.toString(), ScriptedApi.json("{\"id\":\"" + ALEX + "\",\"first_seen_at\":\"2026-11-02T08:00:00Z\","
            + "\"source\":{\"kind\":\"partner\",\"id\":\"s1\",\"partner\":\"pixelwren\"},\"qualification\":\"pending\","
            + "\"welcome\":{\"partner\":\"pixelwren\",\"reward_id\":\"r1\",\"claimed\":false}}"));
        cache.activate();
        cache.joined(ALEX, "juno.play.example");
        cache.tick();
        assertEquals("Pixelwren", value("creator"), "who brought them, at their first join");
        assertEquals("Juno", value("joined_via"), "whose address they typed this time");
        assertEquals("Pixelwren", value("source"));
        assertEquals("no", value("qualified"));
        assertEquals("pending", value("qualification"));
        assertEquals("ready", value("gift_status"));
        assertEquals(1, ready.size(), "a gift waiting: claim-on-join hears it");

        cache.claimed(ALEX);
        assertEquals("claimed", value("gift_status"));
        assertEquals("no", value("has_gift"));
        assertEquals("", value("gift"));
        PlayerState state = cache.get(ALEX).get();
        assertEquals("2026-11-02T08:00:00Z", state.firstSeenAt().toString());
    }

    @Test
    void readAgainWhileSomethingCanChangeOnly() {
        api.players.put(ALEX.toString(), ScriptedApi.json("{\"id\":\"" + ALEX + "\",\"source\":{\"kind\":\"list\",\"id\":\"s2\",\"name\":\"Minecraft-MP\"},"
            + "\"qualification\":\"pending\",\"welcome\":null}"));
        cache.activate();
        cache.joined(ALEX, null);
        cache.tick();
        assertEquals("Minecraft-MP", value("source"));
        assertEquals("", value("creator"));
        assertEquals("none", value("gift_status"));

        api.players.put(ALEX.toString(), ScriptedApi.json("{\"id\":\"" + ALEX + "\",\"source\":{\"kind\":\"list\",\"id\":\"s2\",\"name\":\"Minecraft-MP\"},"
            + "\"qualification\":\"qualified\",\"welcome\":null}"));
        clock.advanceSeconds(9 * 60);
        cache.tick();
        assertEquals("no", value("qualified"), "pending: read again after 10 minutes");
        clock.advanceSeconds(60);
        cache.tick();
        assertEquals("yes", value("qualified"));
        clock.advanceSeconds(3600);
        cache.tick();
        assertEquals(2, api.playerCalls.size(), "qualified and no gift: nothing left to change, never read again");
    }

    @Test
    void aPlayerWhoLeftIsForgotten() {
        cache.activate();
        cache.joined(ALEX, "pixelwren.play.example");
        cache.quit(ALEX);
        cache.tick();
        assertTrue(api.playerCalls.isEmpty());
        assertFalse(cache.get(ALEX).isPresent());
        assertEquals("", value("joined_via"));
        assertEquals("no", value("has_gift"));
        assertEquals("2", value("creators"), "the server's own values need no player");
        assertNull(value("nope"), "an unknown name: PlaceholderAPI leaves it as typed");
        assertEquals("", placeholders.resolve(null, "creator", "yes", "no"), "no player: empty");
    }

    @Test
    void aFailedReadIsTriedAgainLater() {
        api.playerFailure = ScriptedApi.error(503, "unavailable");
        cache.activate();
        cache.joined(ALEX, null);
        cache.tick();
        clock.advanceSeconds(10);
        cache.tick();
        assertEquals(1, api.playerCalls.size(), "unavailable: not before 30 s");
        clock.advanceSeconds(20);
        cache.tick();
        assertEquals(2, api.playerCalls.size());
    }

    @Test
    void hostsAsMinetricComparesThem() {
        assertEquals("play.example", PartnerFeed.host("Play.Example.:25565"));
        assertEquals("a.example", PartnerFeed.host("a.example\0FML3\0"));
        assertEquals("a.example", PartnerFeed.host("a.example///10.0.0.1:1234///1700000000"));
        assertEquals("::1", PartnerFeed.host("[::1]:25565"));
        // 26.4: the address typed before an SRV redirect is _o's, else the host before the properties
        assertEquals("juno.play.example", PartnerFeed.host("node-3.play.example?_o=JUNO.play.example%3A25565&client=qore"));
        assertEquals("juno.play.example", PartnerFeed.host("juno.play.example?client=qore&ref=juno\0FML3\0"));
        // Read as Minetric reads them (its tests/hosts.test.ts): an _o that isn't an address leaves the host before them
        assertEquals("play.example", PartnerFeed.host("play.example?_o=not%20a%20host"));
        assertEquals("play.example", PartnerFeed.host("play.example?_o=saphir.example:abc"));
        assertEquals("play.example", PartnerFeed.host("play.example?_o=%C3"));
        // Spigot's login event appends the port after the properties; a key given twice keeps its last value
        assertEquals("saphir.play.example.com", PartnerFeed.host("node7.host.example?client=qore&src=discover&_o=saphir.play.example.com%3A25565:25601"));
        assertEquals("b.example", PartnerFeed.host("node-3.example?_o=a.example%3A25565&_o=b.example%3A25565"));
        assertNull(PartnerFeed.host("play.example:abc"));
        assertEquals("juno", feed.partnerForHost("node-3.play.example?_o=juno.play.example:25565"));
        assertNull(PartnerFeed.host(" "));
        assertEquals("juno", feed.partnerForHost("JUNO.play.example"));
        assertNull(feed.partnerForHost("play.example"));
    }
}
