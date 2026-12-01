package com.minetric.api;

/**
 * Minetric refused a call or couldn't be reached: {@link #code()} is the API's error code ({@code unknown_game},
 * {@code invalid_api_key}, {@code rate_limited}…), or {@code unreachable} when no answer came.
 *
 * @since 1.0.0
 */
public class MinetricException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;
    private final int status;

    public MinetricException(String code, int status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String code() { return code; }

    /** The HTTP status, 0 when no answer came. */
    public int status() { return status; }
}
