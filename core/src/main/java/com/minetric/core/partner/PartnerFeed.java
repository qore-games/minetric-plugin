package com.minetric.core.partner;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.minetric.api.Partner;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;
import com.minetric.core.util.Json;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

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
     * and trailing dots. Since Minecraft 26.4 the handshake host may carry properties after a {@code ?}
     * ({@code host?key=value&...}, percent-encoded); a client that followed an SRV record puts the SRV target first
     * and the address typed in {@code _o}: the address is {@code _o}'s when there is one, else the host before the
     * {@code ?}. Null when nothing is left.
     */
    public static String host(String raw) {
        if (raw == null) return null;
        String host = raw.trim();
        int cut = host.indexOf('\0');
        if (cut >= 0) host = host.substring(0, cut);
        cut = host.indexOf('/');
        if (cut >= 0) host = host.substring(0, cut);
        int query = host.indexOf('?');
        if (query >= 0) {
            // The address typed when an SRV record redirected the client, when it is one; else the host before them
            String origin = property(host.substring(query + 1), "_o");
            String typed = origin == null || origin.indexOf('?') >= 0 ? null : host(origin);
            if (typed != null && isHostName(typed)) return typed;
            host = host.substring(0, query).trim();
        }
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            host = end > 0 ? host.substring(1, end) : host.substring(1);
        }
        else if (host.indexOf(':') == host.lastIndexOf(':') && host.indexOf(':') >= 0) {
            // A port is digits: anything else isn't an address (as Minetric reads it)
            if (!host.substring(host.indexOf(':') + 1).matches("\\d{0,5}")) return null;
            host = host.substring(0, host.indexOf(':'));
        }
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        host = host.toLowerCase(Locale.ROOT);
        return host.isEmpty() ? null : host;
    }

    private static final Pattern LABEL = Pattern.compile("[a-z0-9_](?:[a-z0-9_-]{0,61}[a-z0-9_])?");

    /** A DNS name (labels of letters, digits, {@code -} and {@code _}), a dotted IPv4 or an IPv6 address */
    static boolean isHostName(String host) {
        if (host.indexOf(':') >= 0) return host.matches("[0-9a-f:.]+");
        if (host.length() > 253) return false;
        for (String label : host.split("\\.", -1)) if (!LABEL.matcher(label).matches()) return false;
        return true;
    }

    /**
     * A property of a 26.4 host's query ({@code key=value} pairs joined by {@code &}, percent-encoded, {@code +} a
     * space), or null; a key given twice keeps its last value, as the game does. A port appended after them (Spigot's
     * login event adds {@code :<port>} to the whole host) is dropped first.
     */
    static String property(String query, String key) {
        String value = null;
        for (String pair : query.replaceFirst(":\\d{1,5}$", "").split("&")) {
            int equals = pair.indexOf('=');
            try {
                String name = URLDecoder.decode(equals < 0 ? pair : pair.substring(0, equals), StandardCharsets.UTF_8);
                if (name.equals(key)) value = equals < 0 ? "" : URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8);
            }
            catch (IllegalArgumentException malformed) {
                // Not percent-encoded as it should be: skipped
            }
        }
        return value;
    }
}
