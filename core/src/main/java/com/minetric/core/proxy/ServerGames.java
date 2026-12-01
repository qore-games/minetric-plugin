package com.minetric.core.proxy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Which of the studio's servers (Minetric's {@code game}) a proxy's backend server belongs to: the config's
 * {@code servers} lists names per Minetric server, {@code *} matching any text ({@code sky-*}); a backend listed
 * nowhere belongs to the default ({@code game}).
 */
public final class ServerGames {

    private static final class Rule {
        final Pattern pattern;
        final String game;

        Rule(Pattern pattern, String game) {
            this.pattern = pattern;
            this.game = game;
        }
    }

    private final List<Rule> rules = new ArrayList<>();
    private final String fallback;

    /** @param servers Minetric server → backend names or patterns, in the config's order */
    public ServerGames(Map<String, ? extends Collection<String>> servers, String fallback) {
        this.fallback = fallback == null ? "" : fallback;
        for (Map.Entry<String, ? extends Collection<String>> entry : servers.entrySet()) {
            for (String name : entry.getValue()) rules.add(new Rule(glob(name), entry.getKey()));
        }
    }

    /** The Minetric server of a backend ({@code ""}: the key's own). */
    public String gameFor(String server) {
        if (server != null) for (Rule rule : rules) if (rule.pattern.matcher(server.toLowerCase(Locale.ROOT)).matches()) return rule.game;
        return fallback;
    }

    private static Pattern glob(String text) {
        String[] parts = text.trim().toLowerCase(Locale.ROOT).split("\\*", -1);
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) regex.append(".*");
            if (!parts[i].isEmpty()) regex.append(Pattern.quote(parts[i]));
        }
        return Pattern.compile(regex.toString());
    }
}
