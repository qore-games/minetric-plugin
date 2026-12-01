package com.minetric.core;

import com.minetric.core.platform.PlatformLog;

import java.util.ArrayList;
import java.util.List;

/** Keeps what was logged. */
public final class TestLog implements PlatformLog {

    public final List<String> lines = new ArrayList<>();

    @Override
    public void info(String message) {
        lines.add("INFO " + message);
    }

    @Override
    public void warn(String message) {
        lines.add("WARN " + message);
    }

    @Override
    public void error(String message, Throwable error) {
        lines.add("ERROR " + message);
    }

    public boolean has(String level, String part) {
        for (String line : lines) if (line.startsWith(level) && line.contains(part)) return true;
        return false;
    }
}
