package com.minetric.core.config;

import com.minetric.core.platform.Role;
import com.minetric.core.proxy.ProxyTracker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** config.yml, read and checked: what the core runs with. Problems found are listed, with what was used instead. */
public final class MinetricConfig {

    public final int configVersion;
    public final String apiKey;
    public final String apiUrl;
    public final int apiVersion;
    public final String game;
    /** Null: auto */
    public final Role role;
    public final Map<String, List<String>> servers;
    public final long afkAfterSeconds;
    public final ProxyTracker.Mode proxySessions;
    /** Run as the console once a gift's claim is recorded */
    public final List<String> giftCommands;
    public final boolean claimOnJoin;
    public final long flushEverySeconds;
    public final long keepDays;
    public final boolean debug;
    public final List<String> problems;

    private MinetricConfig(Map<String, Object> raw) {
        List<String> found = new ArrayList<>();
        this.configVersion = (int) number(raw, "config-version", 1, 1, Integer.MAX_VALUE, found);
        this.apiKey = text(raw, "api-key");
        this.apiUrl = text(raw, "api-url").isEmpty() ? "https://minetric.com" : text(raw, "api-url");
        this.apiVersion = (int) number(raw, "api-version", 1, 1, 1, found);
        this.game = text(raw, "game").toLowerCase(Locale.ROOT);
        String role = text(raw, "role");
        this.role = Role.parse(role);
        if (this.role == null && !role.isEmpty() && !"auto".equalsIgnoreCase(role)) found.add("role: \"" + role + "\" isn't auto, proxy, backend or standalone; using auto");

        Map<String, List<String>> servers = new LinkedHashMap<>();
        Object mapping = raw.get("servers");
        if (mapping instanceof Map) for (Map.Entry<?, ?> entry : ((Map<?, ?>) mapping).entrySet()) {
            List<String> names = new ArrayList<>();
            if (entry.getValue() instanceof List) for (Object name : (List<?>) entry.getValue()) names.add(String.valueOf(name));
            else if (entry.getValue() != null) names.add(String.valueOf(entry.getValue()));
            servers.put(String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT), names);
        }
        this.servers = Collections.unmodifiableMap(servers);

        Map<String, Object> sessions = section(raw, "sessions");
        this.afkAfterSeconds = number(sessions, "afk-after", 300, 30, 86_400, found);
        String proxy = text(sessions, "proxy");
        ProxyTracker.Mode mode = ProxyTracker.Mode.AUTO;
        for (ProxyTracker.Mode candidate : ProxyTracker.Mode.values()) if (candidate.name().equalsIgnoreCase(proxy)) mode = candidate;
        if (!proxy.isEmpty() && !mode.name().equalsIgnoreCase(proxy)) found.add("sessions.proxy: \"" + proxy + "\" isn't auto, always or never; using auto");
        this.proxySessions = mode;

        Map<String, Object> gifts = section(raw, "gifts");
        List<String> commands = new ArrayList<>();
        Object list = gifts.get("commands");
        if (list instanceof List) for (Object command : (List<?>) list) {
            if (command != null && !String.valueOf(command).trim().isEmpty()) commands.add(String.valueOf(command));
        }
        else if (list instanceof String && !((String) list).trim().isEmpty()) commands.add((String) list);
        this.giftCommands = Collections.unmodifiableList(commands);
        this.claimOnJoin = bool(gifts, "claim-on-join", false);

        Map<String, Object> delivery = section(raw, "delivery");
        this.flushEverySeconds = number(delivery, "flush-every", 5, 1, 300, found);
        this.keepDays = number(delivery, "keep-days", 7, 1, 30, found);
        this.debug = bool(raw, "debug", false);
        this.problems = Collections.unmodifiableList(found);
    }

    public static MinetricConfig from(Map<String, Object> raw) {
        return new MinetricConfig(raw);
    }

    public boolean hasKey() {
        return !apiKey.isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> section(Map<String, Object> raw, String key) {
        Object value = raw.get(key);
        return value instanceof Map ? (Map<String, Object>) value : Collections.<String, Object>emptyMap();
    }

    private static String text(Map<String, Object> raw, String key) {
        Object value = raw.get(key);
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static boolean bool(Map<String, Object> raw, String key, boolean fallback) {
        Object value = raw.get(key);
        return value instanceof Boolean ? (Boolean) value : fallback;
    }

    private static long number(Map<String, Object> raw, String key, long fallback, long min, long max, List<String> problems) {
        Object value = raw.get(key);
        if (value == null) return fallback;
        if (!(value instanceof Number)) {
            problems.add(key + ": \"" + value + "\" isn't a number; using " + fallback);
            return fallback;
        }
        long number = ((Number) value).longValue();
        if (number < min || number > max) {
            long used = Math.max(min, Math.min(max, number));
            problems.add(key + ": " + number + " is out of " + min + " to " + max + "; using " + used);
            return used;
        }
        return number;
    }
}
