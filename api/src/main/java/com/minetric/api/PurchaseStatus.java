package com.minetric.api;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * A sale's line changing status: refunded, charged back, disputed, or paid again. Names the line as its
 * {@link Purchase} did.
 *
 * @since 1.0.0
 */
public final class PurchaseStatus {

    /** What happened to the line. */
    public enum Status {
        PAID, REFUNDED, CHARGEBACK, DISPUTED;

        /** As the API writes it ({@code refunded}). */
        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final String provider;
    private final String transaction;
    private final String line;
    private final UUID player;
    private final Status status;
    private final Instant at;
    private final String game;

    public PurchaseStatus(String provider, String transaction, String line, UUID player, Status status, Instant at, String game) {
        this.provider = Purchase.requireText(provider, "provider").toLowerCase(Locale.ROOT);
        this.transaction = Purchase.requireText(transaction, "transaction");
        this.line = Purchase.requireText(line, "line");
        this.player = Objects.requireNonNull(player, "player");
        this.status = Objects.requireNonNull(status, "status");
        this.at = at;
        this.game = game;
    }

    /** Line {@code 0} refunded now, on the plugin's server. */
    public static PurchaseStatus refunded(String provider, String transaction, UUID player) {
        return new PurchaseStatus(provider, transaction, "0", player, Status.REFUNDED, null, null);
    }

    public String provider() { return provider; }
    public String transaction() { return transaction; }
    public String line() { return line; }
    public UUID player() { return player; }
    public Status status() { return status; }
    /** Null: now. */
    public Instant at() { return at; }
    /** Null: the plugin's configured server. */
    public String game() { return game; }
}
