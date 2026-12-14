package dev.ccc.stevesmcp.mod.integration.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

/** Play time and deaths from {@code world/stats/<uuid>.json}. Read-only, size-bounded, never throws. */
final class PlayerStats {

    private static final int FILE_LIMIT = 1024 * 1024;

    /** {@code playTimeTicks} and {@code deaths} are null when the file or the counter is missing. */
    record Values(@Nullable Long playTimeTicks, @Nullable Integer deaths) {
        static final Values NONE = new Values(null, null);
    }

    private PlayerStats() {
    }

    static Values read(MinecraftServer server, UUID uuid) {
        Path file = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(uuid + ".json");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return Values.NONE;
        }
        try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = in.readNBytes(FILE_LIMIT + 1);
            if (bytes.length > FILE_LIMIT) {
                return Values.NONE;
            }
            JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject custom = root.getAsJsonObject("stats").getAsJsonObject("minecraft:custom");
            Long play = number(custom, "minecraft:play_time");
            if (play == null) {
                play = number(custom, "minecraft:play_one_minute"); // the name before 1.17
            }
            Long deaths = number(custom, "minecraft:deaths");
            return new Values(play, deaths == null ? null : (int) Math.min(deaths, Integer.MAX_VALUE));
        } catch (IOException | RuntimeException e) {
            return Values.NONE;
        }
    }

    private static @Nullable Long number(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isNumber()) {
            return null;
        }
        long v = o.get(key).getAsLong();
        return v < 0 ? null : v;
    }
}
