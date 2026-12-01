package com.minetric.core.event;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minetric.api.Purchase;
import com.minetric.api.PurchaseStatus;
import com.minetric.core.platform.JoinInfo;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The events as Minetric's API takes them (its docs/api.md and shared/events.ts): the same shapes as the examples
 * there, and ids that make a repeat harmless.
 */
class EventsTest {

    private static final UUID NOTCH = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
    private static final Instant AT = Instant.parse("2026-12-03T18:04:11Z");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void joinIsOnePerDayAndServer() {
        Event event = Events.joined("lanternfall", NOTCH, "Notch", new JoinInfo("pixelwren.lanternfall.example", "203.0.113.7", true, "fabric"), AT);
        assertEquals(json("{\"id\":\"join:lanternfall:069a79f4-44e9-4726-a5be-fca90e38aaf5:2026-12-03\",\"type\":\"player.joined\",\"at\":\"2026-12-03T18:04:11Z\","
            + "\"player\":{\"id\":\"069a79f4-44e9-4726-a5be-fca90e38aaf5\",\"name\":\"Notch\"},"
            + "\"data\":{\"host\":\"pixelwren.lanternfall.example\",\"ip\":\"203.0.113.7\",\"auth\":\"authenticated\",\"client\":\"fabric\"}}"), event.toJson());
        Event later = Events.joined("lanternfall", NOTCH, "Notch", new JoinInfo("lanternfall.example", "203.0.113.7", null, null), AT.plusSeconds(3600));
        assertEquals(event.id(), later.id(), "the same day: one join");
        assertEquals("unknown", later.toJson().getAsJsonObject("data").get("auth").getAsString());
        assertEquals("join:_:" + NOTCH + ":2026-12-03", Events.joined("", NOTCH, null, new JoinInfo("a.b", "1.2.3.4", false, null), AT).id(), "the key's own server");
    }

    @Test
    void sessionWithOrWithoutActiveTime() {
        Event active = Events.session("lanternfall", NOTCH, AT, AT.plusSeconds(3949), 3420L);
        assertEquals(json("{\"started_at\":\"2026-12-03T18:04:11Z\",\"ended_at\":\"2026-12-03T19:10:00Z\",\"active_seconds\":3420}"), active.toJson().getAsJsonObject("data"));
        assertEquals("2026-12-03T19:10:00Z", active.toJson().get("at").getAsString(), "dated by its end");
        assertEquals("session:lanternfall:" + NOTCH + ":" + AT.toEpochMilli(), active.id());
        assertEquals(json("{\"started_at\":\"2026-12-03T18:04:11Z\",\"ended_at\":\"2026-12-03T19:10:00Z\"}"),
            Events.session("lanternfall", NOTCH, AT, AT.plusSeconds(3949), null).toJson().getAsJsonObject("data"), "a proxy's: the whole session counts");
    }

    @Test
    void premiumPurchaseAsInTheDocs() {
        Purchase purchase = Purchase.premium("shop", "8812").player(NOTCH).product("pass_s3", "Season 3 pass", "pass").amount(1200, "GEMS").code("Pixelwren").at(Instant.parse("2026-12-03T18:20:00Z")).build();
        assertEquals(json("{\"id\":\"purchase:shop:8812:0\",\"type\":\"purchase\",\"at\":\"2026-12-03T18:20:00Z\",\"player\":{\"id\":\"069a79f4-44e9-4726-a5be-fca90e38aaf5\"},"
            + "\"data\":{\"provider\":\"shop\",\"transaction\":\"8812\",\"line\":\"0\",\"product\":{\"id\":\"pass_s3\",\"name\":\"Season 3 pass\",\"category\":\"pass\"},"
            + "\"gross\":1200,\"tax\":0,\"currency\":\"gems\",\"premium\":true,\"code\":\"pixelwren\"}}"), Events.purchase(purchase, AT).toJson());
    }

    @Test
    void moneyPurchaseAndItsRefundNameTheSameLine() {
        Purchase purchase = Purchase.money("Tebex", "tbx-1").line(2).player(NOTCH, "Notch").product("vip").amount(999, "eur").tax(166).build();
        Event event = Events.purchase(purchase, AT);
        assertEquals("purchase:tebex:tbx-1:2", event.id());
        JsonObject data = event.toJson().getAsJsonObject("data");
        assertEquals("EUR", data.get("currency").getAsString());
        assertEquals(166, data.get("tax").getAsInt());
        assertEquals(json("{\"id\":\"vip\"}"), data.getAsJsonObject("product"));
        Event refund = Events.purchaseStatus(new PurchaseStatus("tebex", "tbx-1", "2", NOTCH, PurchaseStatus.Status.CHARGEBACK, null, null), AT);
        assertEquals("purchase-status:tebex:tbx-1:2:chargeback", refund.id());
        assertEquals(json("{\"provider\":\"tebex\",\"transaction\":\"tbx-1\",\"line\":\"2\",\"status\":\"chargeback\"}"), refund.toJson().getAsJsonObject("data"));
    }

    @Test
    void readsBackWhatItWrites() {
        Event event = Events.milestone("lanternfall", NOTCH, "tutorial_done", AT);
        Event back = Event.fromJson(event.toJson());
        assertNotNull(back);
        assertEquals(event.toJson(), back.toJson());
        assertEquals("milestone:lanternfall:" + NOTCH + ":tutorial_done", event.id());
    }
}
