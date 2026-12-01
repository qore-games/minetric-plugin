package com.minetric.api;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * One line of a sale. In real money ({@link #money(String, String)}): revenue, in minor units of an ISO 4217
 * currency ({@code 999} EUR is €9.99), tax included. In the server's premium currency
 * ({@link #premium(String, String)}): what players spent (gems, coins), never revenue, in that currency's units.
 *
 * <p>{@code provider}, {@code transaction} and {@code line} identify the line: the same line sent again (a retried
 * command, a webhook delivered twice) is the same sale.
 *
 * @since 1.0.0
 */
public final class Purchase {

    private final String provider;
    private final String transaction;
    private final String line;
    private final UUID player;
    private final String playerName;
    private final String productId;
    private final String productName;
    private final String category;
    private final long gross;
    private final long tax;
    private final String currency;
    private final boolean premium;
    private final String code;
    private final Instant at;
    private final String game;

    private Purchase(Builder builder) {
        this.provider = builder.provider;
        this.transaction = builder.transaction;
        this.line = builder.line;
        this.player = builder.player;
        this.playerName = builder.playerName;
        this.productId = builder.productId;
        this.productName = builder.productName;
        this.category = builder.category;
        this.gross = builder.gross;
        this.tax = builder.tax;
        this.currency = builder.currency;
        this.premium = builder.premium;
        this.code = builder.code;
        this.at = builder.at;
        this.game = builder.game;
    }

    /** A sale in real money through {@code provider} ({@code tebex}, {@code paynow}, {@code store}). */
    public static Builder money(String provider, String transaction) {
        return new Builder(provider, transaction, false);
    }

    /** A sale in the server's premium currency, made in {@code provider} (your shop plugin's name). */
    public static Builder premium(String provider, String transaction) {
        return new Builder(provider, transaction, true);
    }

    public String provider() { return provider; }
    public String transaction() { return transaction; }
    public String line() { return line; }
    public UUID player() { return player; }
    /** The buyer's name, or null. */
    public String playerName() { return playerName; }
    public String productId() { return productId; }
    /** Null: the product's id is its name. */
    public String productName() { return productName; }
    /** Null: no category. */
    public String category() { return category; }
    /** Amount paid, tax included, in minor units (money) or in the premium currency's units. */
    public long gross() { return gross; }
    public long tax() { return tax; }
    /** ISO 4217 ({@code EUR}) for money, the premium currency's code ({@code gems}) otherwise. */
    public String currency() { return currency; }
    public boolean premium() { return premium; }
    /** The creator code typed at checkout, or null. */
    public String code() { return code; }
    /** When it was bought; null: now. */
    public Instant at() { return at; }
    /** The studio's server it was bought on; null: the plugin's configured one. */
    public String game() { return game; }

    /** Builds a {@link Purchase}: {@code player}, {@code product} and {@code amount} are required. */
    public static final class Builder {

        private final String provider;
        private final String transaction;
        private final boolean premium;
        private String line = "0";
        private UUID player;
        private String playerName;
        private String productId;
        private String productName;
        private String category;
        private long gross = -1;
        private long tax;
        private String currency;
        private String code;
        private Instant at;
        private String game;

        private Builder(String provider, String transaction, boolean premium) {
            this.provider = requireText(provider, "provider").toLowerCase(Locale.ROOT);
            this.transaction = requireText(transaction, "transaction");
            this.premium = premium;
        }

        /** The line of the transaction ({@code 0} unless said): one purchase per line. */
        public Builder line(String line) {
            this.line = requireText(line, "line");
            return this;
        }

        public Builder line(int line) {
            return line(Integer.toString(line));
        }

        public Builder player(UUID player) {
            this.player = Objects.requireNonNull(player, "player");
            return this;
        }

        public Builder player(UUID player, String name) {
            this.playerName = name;
            return player(player);
        }

        /** What was bought: its stable id, its name as players see it (nullable), your category (nullable). */
        public Builder product(String id, String name, String category) {
            this.productId = requireText(id, "product id");
            this.productName = name;
            this.category = category == null ? null : category.toLowerCase(Locale.ROOT);
            return this;
        }

        public Builder product(String id) {
            return product(id, null, null);
        }

        /** Tax included, in minor units of {@code currency} (money), or in its units (premium). */
        public Builder amount(long gross, String currency) {
            if (gross < 0) throw new IllegalArgumentException("gross must not be negative");
            this.gross = gross;
            this.currency = requireText(currency, "currency");
            return this;
        }

        /** The tax within {@code gross} (money only). */
        public Builder tax(long tax) {
            if (tax < 0) throw new IllegalArgumentException("tax must not be negative");
            this.tax = tax;
            return this;
        }

        /** The creator code typed at checkout. */
        public Builder code(String code) {
            this.code = code == null || code.trim().isEmpty() ? null : code.trim().toLowerCase(Locale.ROOT);
            return this;
        }

        public Builder at(Instant at) {
            this.at = at;
            return this;
        }

        /** Another of the studio's servers than the plugin's own. */
        public Builder game(String game) {
            this.game = game;
            return this;
        }

        public Purchase build() {
            if (player == null) throw new IllegalStateException("player is required");
            if (productId == null) throw new IllegalStateException("product is required");
            if (gross < 0 || currency == null) throw new IllegalStateException("amount is required");
            if (premium && tax != 0) throw new IllegalStateException("a premium sale has no tax");
            if (tax > gross) throw new IllegalStateException("tax is more than gross");
            this.currency = premium ? currency.toLowerCase(Locale.ROOT) : currency.toUpperCase(Locale.ROOT);
            return new Purchase(this);
        }
    }

    static String requireText(String value, String what) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(what + " is required");
        return value.trim();
    }
}
