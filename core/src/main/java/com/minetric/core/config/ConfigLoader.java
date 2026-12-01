package com.minetric.core.config;

import com.minetric.core.util.Files2;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads {@code config.yml}: written from the bundled template the first time; keys a newer template adds take their
 * defaults; an older version is migrated ({@link ConfigMigrations}), the old file kept as
 * {@code config.v<version>.yml.bak} and the new one written (without the template's comments: compare with the
 * template in the docs).
 */
public final class ConfigLoader {

    /** The config and what loading it did. */
    public static final class Loaded {
        public final MinetricConfig config;
        public final ConfigMigrations.Result migration;

        Loaded(MinetricConfig config, ConfigMigrations.Result migration) {
            this.config = config;
            this.migration = migration;
        }
    }

    private final ConfigMigrations migrations;

    public ConfigLoader(ConfigMigrations migrations) {
        this.migrations = migrations;
    }

    public Loaded load(Path folder, byte[] template) throws IOException {
        Path file = folder.resolve("config.yml");
        if (!Files.isRegularFile(file)) {
            Files.createDirectories(folder);
            Files2.writeAtomically(file, template, true);
        }
        Map<String, Object> defaults = parse(template);
        Map<String, Object> raw = parse(Files.readAllBytes(file));
        ConfigMigrations.Result migration = migrations.migrate(raw);
        if (migration.changed()) {
            Files.copy(file, folder.resolve("config.v" + migration.from + ".yml.bak"), StandardCopyOption.REPLACE_EXISTING);
            DumperOptions options = new DumperOptions();
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            options.setIndent(2);
            Files2.writeAtomically(file, new Yaml(options).dump(raw).getBytes(StandardCharsets.UTF_8), true);
        }
        return new Loaded(MinetricConfig.from(merge(defaults, raw)), migration);
    }

    public static byte[] read(InputStream in) throws IOException {
        try (InputStream stream = in) {
            return stream.readAllBytes();
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> parse(byte[] yaml) {
        Object root = new Yaml(new SafeConstructor(new LoaderOptions())).load(new String(yaml, StandardCharsets.UTF_8));
        return root instanceof Map ? new LinkedHashMap<>((Map<String, Object>) root) : new LinkedHashMap<String, Object>();
    }

    /** The file's values over the template's, section by section. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> merge(Map<String, Object> defaults, Map<String, Object> values) {
        Map<String, Object> out = new LinkedHashMap<>(defaults);
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            Object base = out.get(entry.getKey());
            Object value = entry.getValue();
            if (base instanceof Map && value instanceof Map && !"servers".equals(entry.getKey())) {
                out.put(entry.getKey(), merge((Map<String, Object>) base, (Map<String, Object>) value));
            }
            else if (value != null || !(base instanceof List)) {
                out.put(entry.getKey(), value);
            }
        }
        return out;
    }
}
