package com.minetric.core.partner;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.minetric.api.Partner;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import com.minetric.core.util.Json;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The server's creators ({@code GET /v1/partners}), read every minute with its ETag (an unchanged feed costs one
 * 304): the API's {@link Partner}s, each creator's gift on this server, and which creator an address belongs to.
 */
public final class PartnerFeed {

    /** A creator's gift on this server (Studio › Rewards). */
    public static final class Reward {
        public final String id;
        public final String name;

        Reward(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private volatile List<Partner> partners = Collections.emptyList();
    private volatile Map<String, Partner> bySlug = Collections.emptyMap();
    private volatile Map<String, String> byHost = Collections.emptyMap();
    private volatile Map<String, Reward> rewards = Collections.emptyMap();
    private volatile String etag;
    private volatile boolean loaded;

    /** Reads the feed again (the core's thread). */
    public void refresh(ApiClient client, String game) throws ApiException {
        ApiClient.Feed feed = client.partners(game, etag);
        if (feed.notModified()) return;
        apply(feed.body());
        etag = feed.etag();
    }

    /** Takes a feed's body (tests use it directly). */
    public void apply(JsonObject body) {
        List<Partner> list = new ArrayList<>();
        Map<String, Partner> slugs = new LinkedHashMap<>();
        Map<String, String> hosts = new LinkedHashMap<>();
        Map<String, Reward> gifts = new LinkedHashMap<>();
        JsonArray items = Json.array(body, "partners");
        if (items != null) for (JsonElement item : items) {
            if (!item.isJsonObject()) continue;
            JsonObject json = item.getAsJsonObject();
            String slug = Json.string(json, "slug");
            if (slug == null) continue;
            JsonObject reward = Json.object(Json.object(json, "welcome"), "reward");
            Partner partner = new Partner(slug, Json.string(json, "name"), Json.string(json, "code"), Json.strings(json.get("hosts")), Json.string(reward, "name"));
            list.add(partner);
            slugs.put(slug, partner);
            for (String host : partner.hosts()) {
                String normalized = host(host);
                if (normalized != null) hosts.put(normalized, slug);
            }
            if (reward != null) gifts.put(slug, new Reward(Json.string(reward, "id"), Json.string(reward, "name")));
        }
        partners = Collections.unmodifiableList(list);
        bySlug = Collections.unmodifiableMap(slugs);
        byHost = Collections.unmodifiableMap(hosts);
        rewards = Collections.unmodifiableMap(gifts);
        loaded = true;
    }

    public List<Partner> partners() {
        return partners;
    }

    /** A creator by slug, or null. */
    public Partner partner(String slug) {
        return slug == null ? null : bySlug.get(slug);
    }

    /** A creator's name, else their slug; null for null. */
    public String name(String slug) {
        Partner partner = partner(slug);
        return partner != null && partner.name() != null ? partner.name() : slug;
    }

    /** The creator whose address this is (the host a player typed, raw), or null. */
    public String partnerForHost(String rawHost) {
        String host = host(rawHost);
        return host == null ? null : byHost.get(host);
    }

    /** A creator's gift here, or null when they offer none (or the feed wasn't read yet). */
    public Reward reward(String slug) {
        return slug == null ? null : rewards.get(slug);
    }

    public boolean loaded() {
        return loaded;
    }

    /** Forgets what it read (the key or server changed). */
    public void reset() {
        partners = Collections.emptyList();
        bySlug = Collections.emptyMap();
        byHost = Collections.emptyMap();
        rewards = Collections.emptyMap();
        etag = null;
        loaded = false;
    }

    /**
     * A host as Minetric compares it (its docs/api.md "Attribution of a first join"): lowercased, without what Forge
     * or BungeeCord append after a {@code \0} or proxies such as TCPShield after a {@code /}, its port, IPv6 brackets
     * and trailing dots. Null when nothing is left.
     */
    public static String host(String raw) {
        if (raw == null) return null;
        String host = raw.trim();
        int cut = host.indexOf('\0');
        if (cut >= 0) host = host.substring(0, cut);
        cut = host.indexOf('/');
        if (cut >= 0) host = host.substring(0, cut);
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            host = end > 0 ? host.substring(1, end) : host.substring(1);
        }
        else if (host.indexOf(':') == host.lastIndexOf(':') && host.indexOf(':') >= 0) {
            host = host.substring(0, host.indexOf(':'));
        }
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        host = host.toLowerCase(Locale.ROOT);
        return host.isEmpty() ? null : host;
    }
}
