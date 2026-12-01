package com.minetric.core.platform;

import java.util.Locale;

/**
 * What this instance sends (docs/architecture.md "Roles"). A network sends each thing once: the proxy the joins (it
 * sees every player arrive, whichever backend they land on), the game servers the sessions with active time; a server
 * on its own does both.
 */
public enum Role {
    /** A game server on its own: joins, sessions, gifts. */
    STANDALONE,
    /** A game server behind a proxy: sessions with active time, gifts; the proxy sends the joins. */
    BACKEND,
    /** BungeeCord or Velocity: joins, and sessions on the servers that don't run Minetric themselves. */
    PROXY;

    /** {@code auto} (null), {@code standalone}, {@code backend} or {@code proxy}. */
    public static Role parse(String value) {
        if (value == null) return null;
        String text = value.trim().toUpperCase(Locale.ROOT);
        for (Role role : values()) if (role.name().equals(text)) return role;
        return null;
    }

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
