package com.minetric.api;

import java.time.Instant;
import java.util.UUID;

/**
 * A player as Minetric sees them on one server: where they came from, whether they qualified (for the creator who
 * brought them), their welcome gift.
 *
 * @since 1.0.0
 */
public final class PlayerState {

    private final UUID id;
    private final Instant firstSeenAt;
    private final String sourceKind;
    private final String sourceName;
    private final String partner;
    private final String qualification;
    private final String giftPartner;
    private final boolean giftClaimed;
    private final String giftReward;
    private final String joinedVia;

    public PlayerState(UUID id, Instant firstSeenAt, String sourceKind, String sourceName, String partner, String qualification,
                       String giftPartner, boolean giftClaimed, String giftReward, String joinedVia) {
        this.id = id;
        this.firstSeenAt = firstSeenAt;
        this.sourceKind = sourceKind;
        this.sourceName = sourceName;
        this.partner = partner;
        this.qualification = qualification;
        this.giftPartner = giftPartner;
        this.giftClaimed = giftClaimed;
        this.giftReward = giftReward;
        this.joinedVia = joinedVia;
    }

    public UUID id() { return id; }
    /** Their first join, or null when not read yet. */
    public Instant firstSeenAt() { return firstSeenAt; }
    /** {@code partner}, {@code direct}, {@code list}, {@code ads}…, or null. */
    public String sourceKind() { return sourceKind; }
    /** Where they came from, as the studio names it ({@code Minecraft-MP}, {@code Direct}, a creator's name), or null. */
    public String sourceName() { return sourceName; }
    /** The slug of the creator who brought them, else null. */
    public String partner() { return partner; }
    /** {@code pending}, {@code qualified}, {@code not_qualified}, {@code review}, or null. */
    public String qualification() { return qualification; }
    /** The creator whose gift they can claim, or null when there is none on this server. */
    public String giftPartner() { return giftPartner; }
    public boolean giftClaimed() { return giftClaimed; }
    /** The gift's name (Studio › Rewards), or null. */
    public String giftReward() { return giftReward; }
    /**
     * The creator whose address they typed to join this time (it can differ from {@link #partner()}, set by their very
     * first join), or null: a creator's address not typed, or the server sits behind a proxy (only the proxy sees it).
     */
    public String joinedVia() { return joinedVia; }
}
