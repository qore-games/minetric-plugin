package com.minetric.core.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The config's versions ({@code config-version}). A release that renames, moves or changes the meaning of a key
 * bumps {@link #CURRENT} and adds a {@link Migration} from the version before: a server updating from any older
 * version runs every step in order, and its old file is kept next to the new one. Keys a release only adds need no
 * migration (their defaults come from the bundled template).
 */
public final class ConfigMigrations {

    /** The version this plugin's template has. */
    public static final int CURRENT = 1;

    /** One step: turns a config of version {@link #from()} into the next. */
    public interface Migration {
        int from();

        String description();

        void apply(Map<String, Object> config);
    }

    /** What migrating did. */
    public static final class Result {
        public final int from;
        public final int to;
        public final List<String> steps;

        Result(int from, int to, List<String> steps) {
            this.from = from;
            this.to = to;
            this.steps = steps;
        }

        public boolean changed() {
            return from != to;
        }
    }

    private final int current;
    private final List<Migration> migrations;

    public ConfigMigrations(int current, List<Migration> migrations) {
        this.current = current;
        this.migrations = migrations;
    }

    /** This release's migrations: none yet (version 1 is the first). */
    public static ConfigMigrations standard() {
        return new ConfigMigrations(CURRENT, Collections.<Migration>emptyList());
    }

    /**
     * Brings a config to the current version, in place.
     *
     * @throws IllegalStateException for a config newer than this plugin (it was downgraded) or a version no
     *     migration starts from
     */
    public Result migrate(Map<String, Object> config) {
        Object raw = config.get("config-version");
        int version = raw instanceof Number ? ((Number) raw).intValue() : 1;
        if (version > current) {
            throw new IllegalStateException("config.yml is version " + version + ", newer than this plugin's (" + current
                + "): update the plugin, or restore the copy of the config the update kept");
        }
        int start = version;
        List<String> steps = new ArrayList<>();
        while (version < current) {
            Migration step = null;
            for (Migration migration : migrations) if (migration.from() == version) step = migration;
            if (step == null) throw new IllegalStateException("No migration from config-version " + version);
            step.apply(config);
            steps.add(step.description());
            version++;
            config.put("config-version", version);
        }
        return new Result(start, version, steps);
    }
}
