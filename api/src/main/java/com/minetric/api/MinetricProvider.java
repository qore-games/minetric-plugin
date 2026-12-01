package com.minetric.api;

/**
 * Where {@link Minetric#get()} finds the plugin: set by Minetric when it enables, cleared when it disables. Other
 * plugins never call {@link #register(Minetric)}.
 *
 * @since 1.0.0
 */
public final class MinetricProvider {

    private static volatile Minetric instance;

    private MinetricProvider() {
    }

    static Minetric get() {
        Minetric current = instance;
        if (current == null) throw new IllegalStateException("Minetric is not enabled on this server");
        return current;
    }

    static boolean isAvailable() {
        return instance != null;
    }

    /** For Minetric itself. */
    public static void register(Minetric minetric) {
        instance = minetric;
    }

    /** For Minetric itself. */
    public static void unregister() {
        instance = null;
    }
}
