package com.minetric.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Minetric from another plugin: what players buy, the milestones they reach, markers on the studio's charts, the
 * creator who brought a player, their welcome gift.
 *
 * <pre>{@code
 * Minetric.get().purchase(Purchase.money("tebex", transactionId)
 *     .player(player.getUniqueId())
 *     .product("vip", "VIP rank", "rank")
 *     .amount(999, "EUR")
 *     .build());
 * }</pre>
 *
 * <p>Events are queued and sent in batches: the calls return at once and never block the server. What can't be sent
 * now waits on disk and is sent later, each event once (its id makes a repeat harmless). Methods that answer
 * something return a {@link CompletableFuture} completed off the server's main thread.
 *
 * <p>The server a call is about is the plugin's configured one ({@code game} in its config), unless the value names
 * another ({@link Purchase.Builder#game(String)}).
 *
 * @since 1.0.0
 */
public interface Minetric {

    /**
     * The running plugin's instance.
     *
     * @throws IllegalStateException when Minetric isn't enabled (declare it as a dependency, or a soft one and check
     *     {@link #isAvailable()})
     */
    static Minetric get() {
        return MinetricProvider.get();
    }

    /** Whether Minetric is enabled on this server. */
    static boolean isAvailable() {
        return MinetricProvider.isAvailable();
    }

    /** The plugin's version, {@code 1.0.0}. */
    String version();

    /** The version of Minetric's web API the plugin speaks ({@code 1}: {@code /v1}). */
    int protocolVersion();

    /** {@code bukkit}, {@code bungee} or {@code velocity}. */
    String platform();

    /** A sale, in real money or in the server's premium currency. Queued. */
    void purchase(Purchase purchase);

    /** A sale refunded, charged back, disputed, or paid again. Queued. */
    void purchaseStatus(PurchaseStatus status);

    /**
     * A milestone a player reached ({@code tutorial_done}): qualification rules can require it.
     *
     * @param key letters, digits, {@code _ . : -}, starting with a letter or digit, at most 64
     */
    void milestone(UUID player, String key);

    /** A milestone on another of the studio's servers. */
    void milestone(String game, UUID player, String key);

    /**
     * A "who sent you?" answer: attributes a player who has none yet to a creator, within 24 hours of their first join.
     *
     * @param partner the creator's slug on Minetric
     */
    void survey(UUID player, String partner);

    /** Puts a marker on the studio's charts (an update, an event, a promotion). Sent at once, not queued. */
    CompletableFuture<MarkerResult> marker(Marker marker);

    /** A player's attribution and welcome gift on this server, asked from Minetric; empty for a player it hasn't seen yet. */
    CompletableFuture<Optional<PlayerState>> player(UUID player);

    /**
     * The same for a player online here, as last read (when they joined, then every few minutes): no network call, so
     * safe anywhere, even every tick. Empty for a player not online or not read yet.
     */
    Optional<PlayerState> cachedPlayer(UUID player);

    /**
     * Claims a player's welcome gift on Minetric, then runs the gift commands of Minetric's config ({@code gifts.commands})
     * for them. Nothing runs unless Minetric recorded the claim; a claim Minetric couldn't answer runs nothing and can be
     * tried again. The player must be online here.
     */
    CompletableFuture<GiftResult> claimGift(UUID player);

    /** The server's active creators, as last read from Minetric (refreshed every minute); empty before the first read. */
    List<Partner> partners();
}
