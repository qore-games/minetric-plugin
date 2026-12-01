package com.minetric.core.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;

/** Small text helpers: placeholders, event ids, names. */
public final class Text {

    private Text() {
    }

    /** {@code {key}} replaced by each value. */
    public static String fill(String template, Map<String, String> values) {
        String out = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            out = out.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return out;
    }

    /**
     * An event id as the API takes it: printable ASCII without spaces, 1 to 128 characters. Other characters become
     * {@code _}; a longer id keeps its start and a hash of the whole, so two long ids stay apart.
     */
    public static String eventId(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            out.append(c >= 0x21 && c <= 0x7e ? c : '_');
        }
        String id = out.length() == 0 ? "_" : out.toString();
        if (id.length() <= 128) return id;
        return id.substring(0, 111) + "~" + sha256(raw).substring(0, 16);
    }

    public static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) hex.append(String.format("%02x", b));
            return hex.toString();
        }
        catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    /**
     * Whether a player name is safe to put in a console command: Minecraft names (letters, digits, {@code _}), and
     * the dots and dashes of offline-mode or Bedrock (Floodgate) names, at most 32. Anything else could add words to
     * the command.
     */
    public static boolean safeName(String name) {
        return name != null && name.matches("[A-Za-z0-9_.\\-*]{1,32}");
    }

    public static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }
}
