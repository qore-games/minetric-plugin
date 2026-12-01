package com.minetric.core.platform;

import java.util.UUID;

/** Who ran a {@code /minetric} command: the console or a player. */
public interface CommandSource {

    /** How a reply reads: the platform picks the colour. */
    enum Tone { INFO, SUCCESS, ERROR, MUTED }

    boolean isConsole();

    boolean hasPermission(String permission);

    void reply(Tone tone, String text);

    /** The player who ran it, or null for the console. */
    UUID playerId();
}
