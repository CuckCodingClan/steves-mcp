package dev.ccc.stevesmcp.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigLoaderTest {

    @TempDir
    Path dir;

    @Test
    void missingFileIsCreatedWithDefaults() throws IOException {
        Path file = dir.resolve("sub/stevesmcp.json");
        McpConfig config = ConfigLoader.loadConfig(file);
        assertEquals(McpConfig.defaults(), config);
        assertEquals("127.0.0.1", config.bind());
        assertEquals(25599, config.port());
        assertEquals("/mcp", config.path());
        assertEquals(2000, config.callTimeoutMs());
        assertEquals(8, config.maxConcurrentCalls());
        assertTrue(Files.exists(file));
        // the written file reads back as the same defaults
        assertEquals(McpConfig.defaults(), ConfigLoader.loadConfig(file));
    }

    @Test
    void partialFileKeepsDefaultsForTheRest() throws IOException {
        Path file = dir.resolve("c.json");
        Files.writeString(file, "{\"port\": 1234, \"disabledTools\": [\"list_mods\"]}");
        McpConfig config = ConfigLoader.loadConfig(file);
        assertEquals(1234, config.port());
        assertEquals(List.of("list_mods"), config.disabledTools());
        assertEquals("127.0.0.1", config.bind());
    }

    @Test
    void invalidValuesAreRejected() throws IOException {
        assertBad("{\"port\": 70000}");
        assertBad("{\"port\": -1}");
        assertBad("{\"port\": \"abc\"}");
        assertBad("{\"port\": 1.5}");
        assertBad("{\"path\": \"mcp\"}");
        assertBad("{\"path\": \"/\"}");
        assertBad("{\"bind\": \"\"}");
        assertBad("{\"callTimeoutMs\": 1}");
        assertBad("{\"maxConcurrentCalls\": 0}");
        assertBad("{\"disabledTools\": [1]}");
        assertBad("{\"disabledTools\": \"x\"}");
        assertBad("{\"allowedOrigins\": [\"\"]}");
        assertBad("{\"allowWrites\": true}");
    }

    @Test
    void notJsonIsRejected() throws IOException {
        assertBad("this is not json");
        assertBad("[1,2]");
        assertBad("");
    }

    @Test
    void networkAndSingleplayerSettingsAreOptIn() throws IOException {
        Path file = dir.resolve("stevesmcp.json");
        McpConfig defaults = ConfigLoader.loadConfig(file);
        assertEquals(List.of(), defaults.allowedHosts());
        assertEquals(false, defaults.shouldStart(false));
        assertEquals(true, defaults.shouldStart(true));
        Files.writeString(file, """
                {"allowedHosts":[" mcp.example:443 "], "enableInSingleplayer":true, "disabledTools":[" list_mods "]}
                """);
        McpConfig config = ConfigLoader.loadConfig(file);
        assertEquals(List.of("mcp.example:443"), config.allowedHosts());
        assertEquals(List.of("list_mods"), config.disabledTools());
        assertEquals(true, config.shouldStart(false));
        assertBad("{\"enableInSingleplayer\": \"true\"}");
    }

    private void assertBad(String content) throws IOException {
        Path file = dir.resolve("bad.json");
        Files.writeString(file, content);
        assertThrows(ConfigException.class, () -> ConfigLoader.loadConfig(file), content);
    }
}
