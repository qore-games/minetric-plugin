package com.minetric.core.platform;

import java.util.UUID;

/** A player on this server or proxy. */
public interface OnlinePlayer {

    UUID id();

    String name();

    /** Their client's language ({@code en_us}), or null when unknown. */
    String locale();

    /** A chat message; {@code §} colour codes allowed. */
    void sendMessage(String text);

    /** On a proxy, the backend server they are on (its name in the proxy's config); null elsewhere. */
    String server();
}
