package com.minetric.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UtilTest {

    @Test
    void serverVersionsOldAndYearly() {
        assertEquals("1.8.8", ServerVersion.parse("1.8.8-R0.1-SNAPSHOT").toString());
        assertEquals("26.3", ServerVersion.parse("26.3-R0.1-SNAPSHOT").toString());
        assertTrue(ServerVersion.parse("26.1").compareTo(ServerVersion.parse("1.21.11")) > 0, "yearly versions come after 1.x");
        assertTrue(ServerVersion.parse("1.21.11-R0.2-SNAPSHOT").compareTo(ServerVersion.parse("1.21.4")) > 0);
        assertTrue(ServerVersion.parse("1.13").atLeast(1, 13));
        assertFalse(ServerVersion.parse("1.12.2").atLeast(1, 13));
        assertNull(ServerVersion.parse("git-Paper-123"));
    }

    @Test
    void eventIdsArePrintableAndBounded() {
        assertEquals("purchase:tebex:tx_1:0", Text.eventId("purchase:tebex:tx 1:0"));
        StringBuilder longId = new StringBuilder();
        for (int i = 0; i < 200; i++) longId.append('x');
        String a = Text.eventId(longId + "a");
        String b = Text.eventId(longId + "b");
        assertEquals(128, a.length());
        assertNotEquals(a, b, "long ids keep a hash of the whole");
    }

    @Test
    void namesSafeInACommand() {
        assertTrue(Text.safeName("Notch"));
        assertTrue(Text.safeName(".BedrockPlayer"));
        assertFalse(Text.safeName("x y"));
        assertFalse(Text.safeName("a;op"));
        assertFalse(Text.safeName(null));
    }
}
