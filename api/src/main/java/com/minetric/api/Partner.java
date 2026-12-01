package com.minetric.api;

import java.util.Collections;
import java.util.List;

/**
 * An active creator of the server, as Minetric's partner feed lists them.
 *
 * @since 1.0.0
 */
public final class Partner {

    private final String slug;
    private final String name;
    private final String code;
    private final List<String> hosts;
    private final String rewardName;

    public Partner(String slug, String name, String code, List<String> hosts, String rewardName) {
        this.slug = slug;
        this.name = name;
        this.code = code;
        this.hosts = hosts == null ? Collections.<String>emptyList() : Collections.unmodifiableList(hosts);
        this.rewardName = rewardName;
    }

    public String slug() { return slug; }
    public String name() { return name; }
    /** Their creator code in the store, or null. */
    public String code() { return code; }
    /** The addresses players type to come through them ({@code pixelwren.play.example.com}). */
    public List<String> hosts() { return hosts; }
    /** Their welcome gift's name on this server, or null when they offer none. */
    public String rewardName() { return rewardName; }
}
