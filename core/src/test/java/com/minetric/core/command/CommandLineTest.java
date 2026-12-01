package com.minetric.core.command;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CommandLineTest {

    @Test
    void wordsOptionsAndQuotes() {
        CommandLine line = CommandLine.parse(new String[] {"purchase", "Notch", "vip", "9.99", "EUR", "name=\"VIP", "rank\"", "code=pixelwren", "tx={transaction}"});
        assertEquals(Arrays.asList("purchase", "Notch", "vip", "9.99", "EUR"), line.words());
        assertEquals("VIP rank", line.option("name"));
        assertEquals("pixelwren", line.option("code"));
        assertEquals("{transaction}", line.option("tx"));
    }

    @Test
    void quotedTitlesAndEmptyValues() {
        CommandLine line = CommandLine.parse("marker \"Update 1.4: the new raid\" kind=update note='' ");
        assertEquals("Update 1.4: the new raid", line.rest(1));
        assertEquals("update", line.option("kind"));
        assertEquals("", line.option("note"));
        assertEquals("Update 1.4", CommandLine.parse("marker Update 1.4").rest(1), "unquoted: the rest of the words");
        assertEquals("ends with a quote", CommandLine.parse("x \"ends with a quote").rest(1), "an unclosed quote runs to the end");
    }

    @Test
    void anEqualsSignInsideAWordIsNoOption() {
        CommandLine line = CommandLine.parse("milestone Notch a=b=c 1+1=2");
        assertEquals("b=c", line.option("a"));
        assertEquals(Arrays.asList("milestone", "Notch", "1+1=2"), line.words());
    }

    @Test
    void moneyByCurrencyDecimals() {
        assertEquals(999, Money.toMinor("9.99", "EUR"));
        assertEquals(999, Money.toMinor("9,99", "eur"));
        assertEquals(150, Money.toMinor("1.5", "USD"));
        assertEquals(1500, Money.toMinor("1500", "JPY"));
        assertEquals(12345, Money.toMinor("12.345", "KWD"));
        assertEquals(1000, Money.toMinor("10.00", "GBP"));
        assertThrows(IllegalArgumentException.class, () -> Money.toMinor("9.999", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> Money.toMinor("1.5", "JPY"));
        assertThrows(IllegalArgumentException.class, () -> Money.toMinor("-1", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> Money.toMinor("ten", "EUR"));
    }
}
