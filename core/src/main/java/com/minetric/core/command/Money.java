package com.minetric.core.command;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Prices as stores write them ({@code 9.99}, {@code 9,99}, {@code 1500}) in minor units, by each ISO 4217
 * currency's decimals: 2 for most, 0 for the yen or the won, 3 for the dinars of Bahrain, Kuwait…
 */
public final class Money {

    private static final Set<String> NO_DECIMALS = new HashSet<>(Arrays.asList(
        "BIF", "CLP", "DJF", "GNF", "ISK", "JPY", "KMF", "KRW", "PYG", "RWF", "UGX", "UYI", "VND", "VUV", "XAF", "XOF", "XPF"));
    private static final Set<String> THREE_DECIMALS = new HashSet<>(Arrays.asList("BHD", "IQD", "JOD", "KWD", "LYD", "OMR", "TND"));

    private Money() {
    }

    public static int decimals(String currency) {
        String code = currency.toUpperCase(Locale.ROOT);
        return NO_DECIMALS.contains(code) ? 0 : THREE_DECIMALS.contains(code) ? 3 : 2;
    }

    /**
     * {@code 9.99} EUR → 999.
     *
     * @throws IllegalArgumentException for something that isn't a non-negative amount, or with more decimals than
     *     the currency has
     */
    public static long toMinor(String amount, String currency) {
        String text = amount.trim().replace(',', '.');
        if (!text.matches("\\d+(\\.\\d+)?")) throw new IllegalArgumentException("\"" + amount + "\" isn't an amount like 9.99");
        BigDecimal value = new BigDecimal(text);
        int decimals = decimals(currency);
        if (value.scale() > decimals) {
            BigDecimal rounded = value.setScale(decimals, RoundingMode.HALF_UP);
            if (rounded.compareTo(value) != 0) throw new IllegalArgumentException(currency.toUpperCase(Locale.ROOT) + " has " + decimals + " decimals: \"" + amount + "\" has more");
            value = rounded;
        }
        return value.movePointRight(decimals).longValueExact();
    }

    public static boolean isCurrencyCode(String code) {
        return code != null && code.matches("[A-Za-z]{3}");
    }

    /** A premium currency's code as the API takes it: lowercase letters, digits, {@code _}, {@code -}. */
    public static boolean isPremiumCode(String code) {
        return code != null && code.toLowerCase(Locale.ROOT).matches("[a-z0-9][a-z0-9_-]{0,31}");
    }
}
