package dev.ccc.stevesmcp.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TokenFileTest {

    @TempDir
    Path dir;

    @Test
    void tokenFileIsCreatedAndReused() throws IOException {
        Path file = dir.resolve("stevesmcp/token");
        String first = ConfigLoader.loadToken(file);
        assertTrue(first.length() >= ConfigLoader.MIN_TOKEN_LENGTH);
        assertTrue(Files.exists(file));
        assertEquals(first, ConfigLoader.loadToken(file));
        assertEquals(first, Files.readString(file).strip());
    }

    @Test
    void tokenFileIsOwnerOnlyOnPosix() throws IOException {
        Path file = dir.resolve("token");
        ConfigLoader.loadToken(file);
        if (Files.getFileAttributeView(file, java.nio.file.attribute.PosixFileAttributeView.class) != null) {
            Set<PosixFilePermission> perms = Files.getPosixFilePermissions(file);
            assertEquals(PosixFilePermissions.fromString("rw-------"), perms);
        }
    }

    @Test
    void generatedTokensDiffer() {
        assertNotEquals(ConfigLoader.generateToken(), ConfigLoader.generateToken());
    }

    @Test
    void shortTokenFileIsRejected() throws IOException {
        Path file = dir.resolve("token");
        Files.writeString(file, "\uFEFF " + "a".repeat(31) + "\n");
        assertTrue(assertThrows(ConfigException.class, () -> ConfigLoader.loadToken(file))
                .getMessage().contains("32 characters"));
    }

    @Test
    void tokenFileStripsUtf8BomAndWhitespace() throws IOException {
        Path file = dir.resolve("token");
        String token = "0123456789abcdef".repeat(2);
        Files.writeString(file, "\uFEFF \t" + token + "\r\n");
        assertEquals(token, ConfigLoader.loadToken(file));
    }

    @Test
    void loadCreatesBothFilesAndRedactsTheTokenInToString() throws IOException {
        ConfigLoader.Loaded loaded = ConfigLoader.load(dir.resolve("stevesmcp"));
        assertTrue(Files.exists(dir.resolve("stevesmcp/stevesmcp.json")));
        assertTrue(Files.exists(dir.resolve("stevesmcp/token")));
        assertTrue(!loaded.toString().contains(loaded.token()));
    }
}
