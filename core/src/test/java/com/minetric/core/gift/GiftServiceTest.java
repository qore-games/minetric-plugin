package com.minetric.core.gift;

import com.minetric.api.GiftResult;
import com.minetric.api.GiftResult.Status;
import com.minetric.core.ScriptedApi;
import com.minetric.core.TestClock;
import com.minetric.core.TestPlatform;
import com.minetric.core.partner.PartnerFeed;
import com.minetric.core.player.PlayerCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GiftServiceTest {

    private static final String CLAIMED = "{\"partner\":\"pixelwren\",\"reward\":{\"id\":\"r1\",\"name\":\"Starter crate\",\"payload\":{}}}";

    @TempDir
    Path folder;

    private final TestPlatform platform = new TestPlatform();
    private final ScriptedApi api = new ScriptedApi();
    private final PartnerFeed feed = new PartnerFeed();
    private final AtomicInteger flushes = new AtomicInteger();
    private PlayerCache cache;
    private UUID alex;

    @BeforeEach
    void setUp() {
        feed.apply(ScriptedApi.json("{\"partners\":[{\"slug\":\"pixelwren\",\"name\":\"Pixel \\\"Wren\\\"\",\"hosts\":[\"pixelwren.play.example\"],"
            + "\"welcome\":{\"reward\":{\"id\":\"r1\",\"name\":\"Starter crate\",\"payload\":{}}}}]}"));
        cache = new PlayerCache(new TestClock("2026-12-01T10:00:00Z"), () -> api, () -> "lanternfall", feed, platform.log);
        alex = platform.join("Alex").id();
        cache.joined(alex, "pixelwren.play.example");
    }

    private GiftService service(String... commands) {
        return new GiftService(platform, () -> api, player -> "lanternfall", feed, cache, flushes::incrementAndGet, folder.resolve("gifts.json"),
            new GiftService.Settings(Arrays.asList(commands), false));
    }

    @Test
    void theCommandsRunOnceMinetricRecordedTheClaim() {
        api.claims.add(ScriptedApi.json(CLAIMED));
        GiftResult result = service("/give {player} diamond 3", "say {creator} gave {reward} ({creator_id}, {reward_id}) to {uuid}").claim(alex);
        assertEquals(Status.CLAIMED, result.status());
        assertEquals("pixelwren", result.creator());
        assertEquals("Starter crate", result.rewardName());
        assertEquals(Arrays.asList("give Alex diamond 3", "say Pixel Wren gave Starter crate (pixelwren, r1) to " + alex), platform.commands,
            "a creator's name can't add quotes to a command");
        assertEquals(alex, platform.commandsFor, "for the platform's placeholders (PlaceholderAPI): the player's");
    }

    @Test
    void noAnswerRunsNothingAndTheNextClaimGivesIt() {
        api.claims.add(ScriptedApi.error(0, "unreachable"));
        GiftResult lost = service("give {player} diamond 3").claim(alex);
        assertEquals(Status.FAILED, lost.status());
        assertTrue(platform.commands.isEmpty(), "Minetric didn't answer: nothing runs");

        // A restart in between: the lost claim is remembered on disk. Minetric had recorded it
        api.claims.add(ScriptedApi.error(409, "already_claimed"));
        GiftResult retried = service("give {player} diamond 3").claim(alex);
        assertEquals(Status.CLAIMED, retried.status(), "this server's own claim: given now");
        assertEquals("Starter crate", retried.rewardName(), "from the partner feed");
        assertEquals(Collections.singletonList("give Alex diamond 3"), platform.commands);

        api.claims.add(ScriptedApi.error(409, "already_claimed"));
        assertEquals(Status.ALREADY_CLAIMED, service("give {player} diamond 3").claim(alex).status(), "once only");
        assertEquals(1, platform.commands.size());
    }

    @Test
    void aRefusalRunsNothing() {
        GiftService gifts = service("give {player} diamond 3");
        api.claims.add(ScriptedApi.error(409, "already_claimed"));
        assertEquals(Status.ALREADY_CLAIMED, gifts.claim(alex).status());
        api.claims.add(ScriptedApi.error(404, "no_welcome"));
        assertEquals(Status.NO_GIFT, gifts.claim(alex).status());
        api.claims.add(ScriptedApi.error(403, "forbidden"));
        assertEquals(Status.FAILED, gifts.claim(alex).status());
        api.claims.add(ScriptedApi.error(409, "already_claimed"));
        assertEquals(Status.ALREADY_CLAIMED, gifts.claim(alex).status(), "a refusal isn't a claim that may have been recorded");
        assertTrue(platform.commands.isEmpty());
    }

    @Test
    void aPlayerMinetricDoesntKnowYetGetsTheQueueSentFirst() {
        GiftService gifts = service("give {player} diamond 3");
        api.claims.add(ScriptedApi.error(404, "unknown_player"));
        api.claims.add(ScriptedApi.json(CLAIMED));
        assertEquals(Status.CLAIMED, gifts.claim(alex).status());
        assertEquals(1, flushes.get());
        assertEquals(2, api.claimCalls.size());

        api.claims.add(ScriptedApi.error(404, "unknown_player"));
        api.claims.add(ScriptedApi.error(404, "unknown_player"));
        assertEquals(Status.UNKNOWN_PLAYER, gifts.claim(alex).status(), "still unknown once sent: their join is on the proxy's side");
        assertEquals(1, platform.commands.size());
    }

    @Test
    void namesThatCantGoInACommandAreRefusedBeforeClaiming() {
        UUID odd = platform.join("Alex Smith").id();
        GiftResult result = service("give {player} diamond 3").claim(odd);
        assertEquals(Status.FAILED, result.status());
        assertTrue(api.claimCalls.isEmpty(), "not claimed: the gift stays theirs");

        api.claims.add(ScriptedApi.json(CLAIMED));
        assertEquals(Status.CLAIMED, service("lp user {uuid} parent add starter").claim(odd).status(), "{uuid} is always safe");
    }

    @Test
    void aPlayerNotOnlineIsntClaimed() {
        GiftResult result = service().claim(UUID.randomUUID());
        assertEquals(Status.FAILED, result.status());
        assertTrue(api.claimCalls.isEmpty());
    }

    @Test
    void studioTextLosesWhatCouldBreakACommand() {
        assertEquals("Starter crate", GiftService.plain("Starter \"crate\"\n"));
        assertEquals("Wren", GiftService.plain("§cWren\\"));
        assertEquals("Wren player_ip", GiftService.plain("Wren %player_ip%"), "nothing for PlaceholderAPI to expand");
        List<String> none = Collections.emptyList();
        assertEquals(none, new GiftService.Settings(Arrays.asList(" ", "/"), false).commands);
    }
}
