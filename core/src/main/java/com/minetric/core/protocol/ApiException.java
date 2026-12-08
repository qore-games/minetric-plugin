package com.minetric.core.protocol;

import com.minetric.api.MinetricException;

/**
 * A call Minetric refused, or one that got no answer ({@code unreachable}, status 0). {@link #temporary()} says
 * whether the same call may work later as it is (rate limited, unavailable, no answer).
 */
public final class ApiException extends MinetricException {

    private static final long serialVersionUID = 1L;

    private final long retryAfterSeconds;

    public ApiException(String code, int status, String message, long retryAfterSeconds) {
        super(code, status, message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static ApiException unreachable(String message) {
        return new ApiException("unreachable", 0, message, 0);
    }

    /** No answer, a rate limit, Minetric unavailable or failing: the same call later may work. */
    public boolean temporary() {
        return status() == 0 || status() == 429 || status() >= 500;
    }

    /** Minetric has no such server for this key, or the key is limited to another one. */
    public boolean unknownGame() {
        String code = code();
        return "unknown_game".equals(code) || "game_not_allowed".equals(code);
    }

    /** A key or game that doesn't work: the owner must fix the config, sending again changes nothing. */
    public boolean configuration() {
        String code = code();
        return status() == 401 || status() == 403 || "unknown_game".equals(code) || "game_required".equals(code);
    }

    /** Seconds Minetric asked to wait ({@code Retry-After}), 0 when it didn't say. */
    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
