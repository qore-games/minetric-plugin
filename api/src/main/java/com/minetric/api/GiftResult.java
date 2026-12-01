package com.minetric.api;

/**
 * What claiming a player's welcome gift did ({@link Minetric#claimGift}). Only {@link Status#CLAIMED} ran the
 * gift's commands; anything else gave nothing.
 *
 * @since 1.0.0
 */
public final class GiftResult {

    /** How the claim went. */
    public enum Status {
        /** Claimed now: the gift's commands ran. */
        CLAIMED,
        /** Claimed before: nothing ran. */
        ALREADY_CLAIMED,
        /** No creator brought this player, or their creator offers no gift on this server. */
        NO_GIFT,
        /** Minetric doesn't know the player yet (their first join is on its way): try again in a minute. */
        UNKNOWN_PLAYER,
        /** Minetric couldn't be reached or refused: nothing ran, nothing was marked; try again later. */
        FAILED
    }

    private final Status status;
    private final String creator;
    private final String rewardId;
    private final String rewardName;
    private final String message;

    public GiftResult(Status status, String creator, String rewardId, String rewardName, String message) {
        this.status = status;
        this.creator = creator;
        this.rewardId = rewardId;
        this.rewardName = rewardName;
        this.message = message;
    }

    public Status status() { return status; }
    /** The creator's slug, when known. */
    public String creator() { return creator; }
    /** The reward's id on Minetric (Studio › Rewards), when known. */
    public String rewardId() { return rewardId; }
    public String rewardName() { return rewardName; }
    /** Why it failed, for logs. */
    public String message() { return message; }
}
