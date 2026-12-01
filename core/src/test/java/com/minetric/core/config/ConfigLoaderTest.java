package com.minetric.core.config;

import com.minetric.core.platform.Role;
import com.minetric.core.proxy.ProxyTracker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLoaderTest {

    @TempDir
    Path folder;

    private static byte[] template() throws Exception {
        try (InputStream in = ConfigLoaderTest.class.getResourceAsStream("/config.yml")) {
            return ConfigLoader.read(in);
        }
    }

    @Test
    void writesTheTemplateTheFirstTime() throws Exception {
        ConfigLoader.Loaded loaded = new ConfigLoader(ConfigMigrations.standard()).load(folder, template());
        MinetricConfig config = loaded.config;
        assertTrue(Files.exists(folder.resolve("config.yml")));
        assertFalse(config.hasKey());
        assertNull(config.role, "auto");
        assertEquals(300, config.afkAfterSeconds);
        assertEquals(ProxyTracker.Mode.AUTO, config.proxySessions);
        assertEquals(Collections.emptyList(), config.giftCommands);
        assertFalse(config.claimOnJoin);
        assertEquals("https://minetric.com", config.apiUrl);
        assertEquals(ConfigMigrations.CURRENT, config.configVersion);
        assertTrue(config.problems.isEmpty(), config.problems.toString());
    }

    @Test
    void keysMissingFromAnOlderFileTakeTheirDefaults() throws Exception {
        Files.write(folder.resolve("config.yml"), ("config-version: 1\napi-key: mtr_x\ngame: Lanternfall\nrole: backend\n"
            + "servers:\n  sky: [\"sky-*\"]\ngifts:\n  commands: [\"give {player} bread\"]\nsessions:\n  afk-after: 10\n  proxy: sometimes\n").getBytes(StandardCharsets.UTF_8));
        MinetricConfig config = new ConfigLoader(ConfigMigrations.standard()).load(folder, template()).config;
        assertEquals("lanternfall", config.game);
        assertEquals(Role.BACKEND, config.role);
        assertEquals(Collections.singletonList("sky-*"), config.servers.get("sky"));
        assertEquals(Collections.singletonList("give {player} bread"), config.giftCommands);
        assertFalse(config.claimOnJoin, "not in the file: the template's default");
        assertEquals(5, config.flushEverySeconds);
        assertEquals(30, config.afkAfterSeconds, "clamped");
        assertEquals(2, config.problems.size(), config.problems.toString());
    }

    @Test
    void migratesAnOlderVersionAndKeepsTheOldFile() throws Exception {
        Files.write(folder.resolve("config.yml"), "config-version: 1\nkey: mtr_old\n".getBytes(StandardCharsets.UTF_8));
        ConfigMigrations.Migration renameKey = new ConfigMigrations.Migration() {
            public int from() { return 1; }
            public String description() { return "key is now api-key"; }
            public void apply(Map<String, Object> config) { config.put("api-key", config.remove("key")); }
        };
        ConfigLoader.Loaded loaded = new ConfigLoader(new ConfigMigrations(2, Collections.singletonList(renameKey))).load(folder, template());
        assertEquals("mtr_old", loaded.config.apiKey);
        assertEquals(1, loaded.migration.from);
        assertEquals(2, loaded.migration.to);
        assertTrue(Files.exists(folder.resolve("config.v1.yml.bak")));
        assertTrue(new String(Files.readAllBytes(folder.resolve("config.yml")), StandardCharsets.UTF_8).contains("config-version: 2"));
    }

    @Test
    void refusesAConfigNewerThanThePlugin() throws Exception {
        Files.write(folder.resolve("config.yml"), "config-version: 9\n".getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalStateException.class, () -> new ConfigLoader(ConfigMigrations.standard()).load(folder, template()));
    }
}
