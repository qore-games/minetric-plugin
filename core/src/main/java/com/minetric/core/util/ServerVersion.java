package com.minetric.core.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Minecraft version, the old numbering ({@code 1.8.8}, {@code 1.21.11}) and the yearly one ({@code 26.3}), as
 * Bukkit's {@code getBukkitVersion()} writes them ({@code 1.8.8-R0.1-SNAPSHOT}, {@code 26.3-R0.1-SNAPSHOT}).
 * Compared in that order: every yearly version is after every {@code 1.x}.
 */
public final class ServerVersion implements Comparable<ServerVersion> {

    private static final Pattern NUMBERS = Pattern.compile("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?");

    private final int major;
    private final int minor;
    private final int patch;

    public ServerVersion(int major, int minor, int patch) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
    }

    /** The version at the start of {@code text}, or null when there is none. */
    public static ServerVersion parse(String text) {
        if (text == null) return null;
        Matcher matcher = NUMBERS.matcher(text.trim());
        if (!matcher.find()) return null;
        return new ServerVersion(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
            matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3)));
    }

    public boolean atLeast(int major, int minor) {
        return compareTo(new ServerVersion(major, minor, 0)) >= 0;
    }

    @Override
    public int compareTo(ServerVersion other) {
        if (major != other.major) return Integer.compare(major, other.major);
        if (minor != other.minor) return Integer.compare(minor, other.minor);
        return Integer.compare(patch, other.patch);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ServerVersion && compareTo((ServerVersion) other) == 0;
    }

    @Override
    public int hashCode() {
        return (major * 1000 + minor) * 1000 + patch;
    }

    @Override
    public String toString() {
        return patch == 0 && major > 1 ? major + "." + minor : major + "." + minor + "." + patch;
    }
}
