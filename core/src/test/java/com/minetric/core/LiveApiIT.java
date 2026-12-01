package com.minetric.core;

import com.google.gson.JsonObject;
import com.minetric.api.Marker;
import com.minetric.api.MarkerResult;
import com.minetric.api.Purchase;
import com.minetric.api.PurchaseStatus;
import com.minetric.core.event.Event;
import com.minetric.core.event.Events;
import com.minetric.core.http.UrlConnectionTransport;
import com.minetric.core.partner.PartnerFeed;
import com.minetric.core.platform.JoinInfo;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import com.minetric.core.protocol.v1.V1Client;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Against a running Minetric (a development server with creators on the game): every event the plugin sends is
 * taken, the partner feed, a player's state, a claim and a marker read as the plugin expects. Skipped unless
 * MINETRIC_IT_URL is set: `MINETRIC_IT_URL=http://[::1]:4200 MINETRIC_IT_KEY=<a key of that server>
 * MINETRIC_IT_GAME=<a game slug> ./gradlew :core:test --tests '*LiveApiIT'`.
 */
@EnabledIfEnvironmentVariable(named = "MINETRIC_IT_URL", matches = ".+")
class LiveApiIT {

    private final String game = System.getenv().getOrDefault("MINETRIC_IT_GAME", "");
    private final ApiClient api = new V1Client(System.getenv("MINETRIC_IT_URL"), System.getenv("MINETRIC_IT_KEY"), "Minetric-Plugin/it", new UrlConnectionTransport(5000, 15000));

    @Test
    void everyEventIsTaken() throws Exception {
        UUID player = UUID.randomUUID();
        Instant now = Instant.now();
        Instant start = now.minusSeconds(3600);
        String tx = "it-" + player;
        List<Event> events = Arrays.asList(
            Events.joined(game, player, "ItPlayer", new JoinInfo("play.example.com:25565", "203.0.113.9", true, "vanilla"), start),
            Events.session(game, player, start, now.minusSeconds(60), 2400L),
            Events.milestone(game, player, "tutorial_done", now.minusSeconds(1800)),
            Events.purchase(Purchase.money("store", tx).player(player, "ItPlayer").product("vip", "VIP rank", "rank").amount(999, "EUR").tax(166).code("pixelwren").at(now.minusSeconds(1200)).build(), now),
            Events.purchase(Purchase.premium("shop", tx + "-p").player(player).product("pass", "Season pass", "pass").amount(950, "gems").at(now.minusSeconds(900)).build(), now),
            Events.purchaseStatus(new PurchaseStatus("store", tx, "0", player, PurchaseStatus.Status.REFUNDED, now.minusSeconds(60), null), now),
            Events.survey(game, player, "pixelwren", now.minusSeconds(3000)));
        ApiClient.BatchResult result = api.sendEvents(game, events);
        assertEquals(0, result.rejected.size(), () -> result.rejected.get(0).code + ": " + result.rejected.get(0).message);
        assertEquals(events.size(), result.accepted + result.duplicates);
        ApiClient.BatchResult again = api.sendEvents(game, events);
        assertEquals(events.size(), again.duplicates, "the same ids again: duplicates");

        JsonObject state = api.player(game, player.toString());
        assertNotNull(state, "Minetric knows the player now");
    }

    @Test
    void theFeedAPlayerAClaimAndAMarker() throws Exception {
        PartnerFeed feed = new PartnerFeed();
        feed.refresh(api, game);
        assertTrue(feed.loaded());
        assertFalse(feed.partners().isEmpty(), "the seed's game has creators");
        assertEquals(null, api.player(game, UUID.randomUUID().toString()), "an unknown player is null");
        try {
            api.claim(game, UUID.randomUUID().toString());
        }
        catch (ApiException error) {
            assertTrue(Arrays.asList("unknown_player", "no_welcome").contains(error.code()), error.code());
        }
        String id = "it-marker-" + UUID.randomUUID();
        MarkerResult first = api.marker(Marker.of(Marker.Kind.OTHER, "Plugin integration test").withId(id), game);
        MarkerResult second = api.marker(Marker.of(Marker.Kind.OTHER, "Plugin integration test").withId(id), game);
        assertTrue(first.created());
        assertFalse(second.created());
        assertEquals(first.id(), second.id());
    }
}
