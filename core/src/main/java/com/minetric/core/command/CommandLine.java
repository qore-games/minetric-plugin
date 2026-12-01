package com.minetric.core.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A command's words: positional ones, and {@code key=value} options (keys lowercased), with quotes for spaces
 * ({@code name="VIP rank"}, {@code "Update 1.4"}). Platforms split arguments on spaces; they are joined again here,
 * so a store's placeholder holding spaces works when quoted.
 */
public final class CommandLine {

    private final List<String> words;
    private final Map<String, String> options;

    private CommandLine(List<String> words, Map<String, String> options) {
        this.words = Collections.unmodifiableList(words);
        this.options = Collections.unmodifiableMap(options);
    }

    public static CommandLine parse(String[] args) {
        return parse(String.join(" ", args));
    }

    public static CommandLine parse(String line) {
        List<String> words = new ArrayList<>();
        Map<String, String> options = new LinkedHashMap<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        // A token was started (an empty quoted value counts)
        boolean started = false;
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == quote) quoted = false;
                else if (c == '\\' && i + 1 < line.length() && line.charAt(i + 1) == quote) current.append(line.charAt(++i));
                else current.append(c);
                continue;
            }
            if ((c == '"' || c == '\'') && (current.length() == 0 || current.charAt(current.length() - 1) == '=')) {
                quoted = true;
                quote = c;
                started = true;
                continue;
            }
            if (Character.isWhitespace(c)) {
                if (started) add(current.toString(), words, options);
                current.setLength(0);
                started = false;
                continue;
            }
            current.append(c);
            started = true;
        }
        if (started) add(current.toString(), words, options);
        return new CommandLine(words, options);
    }

    private static void add(String token, List<String> words, Map<String, String> options) {
        int equals = token.indexOf('=');
        if (equals > 0 && token.substring(0, equals).matches("[A-Za-z][A-Za-z0-9_-]*")) {
            options.put(token.substring(0, equals).toLowerCase(Locale.ROOT), token.substring(equals + 1));
        }
        else {
            words.add(token);
        }
    }

    public List<String> words() { return words; }

    public String word(int index) {
        return index < words.size() ? words.get(index) : null;
    }

    /** The words from {@code index} on, joined: a title typed without quotes. */
    public String rest(int index) {
        return index < words.size() ? String.join(" ", words.subList(index, words.size())) : "";
    }

    public String option(String key) {
        return options.get(key);
    }

    public Map<String, String> options() { return options; }
}
