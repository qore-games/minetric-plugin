package com.minetric.core.platform;

/** The platform's logger, prefixed with the plugin's name by the platform. */
public interface PlatformLog {

    void info(String message);

    void warn(String message);

    void error(String message, Throwable error);

    default void error(String message) {
        error(message, null);
    }
}
