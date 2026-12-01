package com.minetric.api;

import java.time.LocalDate;
import java.util.Locale;

/**
 * A marker on the studio's Sales and Growth charts: what happened on a day or over days. Its page on Minetric
 * compares the days before it with the days after. Typically posted by a deploy, with an {@code id} so that the
 * same deploy posted twice makes one marker.
 *
 * @since 1.0.0
 */
public final class Marker {

    /** What the marker is. */
    public enum Kind {
        UPDATE, EVENT, PROMOTION, CREATOR, MARKETING, OUTAGE, OTHER;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** {@code update} → {@link #UPDATE}; null for anything else. */
        public static Kind parse(String value) {
            if (value == null) return null;
            for (Kind kind : values()) if (kind.wire().equals(value.trim().toLowerCase(Locale.ROOT))) return kind;
            return null;
        }
    }

    private final String id;
    private final Kind kind;
    private final String title;
    private final String note;
    private final LocalDate startsOn;
    private final LocalDate endsOn;
    private final String game;

    private Marker(String id, Kind kind, String title, String note, LocalDate startsOn, LocalDate endsOn, String game) {
        this.id = id;
        this.kind = kind;
        this.title = title;
        this.note = note;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
        this.game = game;
    }

    /**
     * A marker of today, on the plugin's server.
     *
     * @param title 1 to 80 characters ({@code "Update 1.4: the new raid"})
     */
    public static Marker of(Kind kind, String title) {
        return new Marker(null, kind, title, null, null, null, null);
    }

    /** Your own id (1 to 128 printable characters): the same id again makes no second marker. */
    public Marker withId(String id) {
        return new Marker(id, kind, title, note, startsOn, endsOn, game);
    }

    /** Up to 500 characters. */
    public Marker withNote(String note) {
        return new Marker(id, kind, title, note, startsOn, endsOn, game);
    }

    /** Its first and last day (UTC); {@code endsOn} null for a single day. */
    public Marker on(LocalDate startsOn, LocalDate endsOn) {
        return new Marker(id, kind, title, note, startsOn, endsOn, game);
    }

    /** Another of the studio's servers; {@code ""}: every server. */
    public Marker forGame(String game) {
        return new Marker(id, kind, title, note, startsOn, endsOn, game);
    }

    public String id() { return id; }
    public Kind kind() { return kind; }
    public String title() { return title; }
    public String note() { return note; }
    /** Null: today. */
    public LocalDate startsOn() { return startsOn; }
    public LocalDate endsOn() { return endsOn; }
    /** Null: the plugin's server; {@code ""}: every server. */
    public String game() { return game; }
}
