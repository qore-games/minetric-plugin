package com.minetric.api;

/**
 * The marker Minetric holds after {@link Minetric#marker(Marker)}: made now, or the one made the first time this
 * {@code id} was sent.
 *
 * @since 1.0.0
 */
public final class MarkerResult {

    private final String id;
    private final boolean created;

    public MarkerResult(String id, boolean created) {
        this.id = id;
        this.created = created;
    }

    /** Minetric's id of the marker. */
    public String id() { return id; }

    /** False when the same id was sent before. */
    public boolean created() { return created; }
}
