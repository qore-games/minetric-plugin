package com.minetric.core.platform;

import java.util.UUID;

/**
 * Where game work runs. The core does its networking and bookkeeping on its own thread; it comes here only for what
 * must touch the game: running a command, messaging a player.
 */
public interface Scheduler {

    /** On the server's main thread (Folia: the global region; a proxy: any thread). */
    void sync(Runnable task);

    /** On the thread that owns the player (Folia: their region), after {@code delayMillis}; dropped if they left. */
    void forPlayer(UUID player, long delayMillis, Runnable task);
}
