package dev.ccc.stevesmcp.mod.integration.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Reads only persisted data; never calls GameProfileCache.get(name) (which can resolve and write profiles). */
final class OfflinePlayerReader {
    private static final long FILE_LIMIT = 4L * 1024 * 1024;
    private static final int CACHE_LIMIT = 1024 * 1024;

    private OfflinePlayerReader() {}

    static WorldReader.OfflinePlayer read(MinecraftServer server, String nameOrUuid) {
        var players = server.getPlayerList();
        boolean byUuid = nameOrUuid.length() == 36; // argument has been validated
        if (!byUuid && players.getPlayerByName(nameOrUuid) != null) {
            throw online();
        }
        UUID uuid = byUuid ? UUID.fromString(nameOrUuid) : cachedUuid(server, nameOrUuid);
        if (uuid == null && !server.usesAuthentication()) {
            uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nameOrUuid).getBytes(StandardCharsets.UTF_8));
        }
        if (uuid == null) {
            throw new ToolNotAvailableException("no saved name match; try get_offline_player with the player's UUID");
        }
        if (players.getPlayer(uuid) != null) {
            throw online();
        }
        Path file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(uuid + ".dat");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ToolNotAvailableException("no saved playerdata for this player; check the UUID or try get_player when online");
        }
        try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.size(file) > FILE_LIMIT) {
                throw new ToolNotAvailableException("saved playerdata exceeds the size limit");
            }
            CompoundTag data = NbtIo.readCompressed(in, NbtAccounter.create(FILE_LIMIT));
            String seen = Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toInstant().toString();
            return readData(uuid, seen, data, PlayerStats.read(server, uuid));
        } catch (IOException | net.minecraft.ReportedException e) {
            throw new ToolNotAvailableException("saved playerdata could not be read or exceeds the NBT size limit");
        }
    }

    private static ToolNotAvailableException online() {
        return new ToolNotAvailableException("player is online; use get_player or get_player_inventory");
    }

    private static UUID cachedUuid(MinecraftServer server, String name) {
        Path path = server.getServerDirectory().resolve("usercache.json");
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = in.readNBytes(CACHE_LIMIT + 1);
            if (bytes.length <= CACHE_LIMIT && JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                    instanceof com.google.gson.JsonArray entries) {
                for (var entry : entries) {
                    if (entry instanceof JsonObject profile && profile.has("name") && profile.has("uuid")
                            && profile.get("name").isJsonPrimitive() && profile.get("uuid").isJsonPrimitive()
                            && name.equalsIgnoreCase(profile.get("name").getAsString())) {
                        return UUID.fromString(profile.get("uuid").getAsString());
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // No network lookup or cache mutation; callers can supply the UUID instead.
        }
        return null;
    }

    private static WorldReader.OfflinePlayer readData(UUID uuid, String seen, CompoundTag data,
                                                      PlayerStats.Values stats) {
        var pos = data.getList("Pos", Tag.TAG_DOUBLE);
        var dimension = ResourceLocation.tryParse(data.getString("Dimension"));
        if (pos.size() != 3 || !Double.isFinite(pos.getDouble(0)) || !Double.isFinite(pos.getDouble(1))
                || !Double.isFinite(pos.getDouble(2)) || !data.contains("Dimension", Tag.TAG_STRING)
                || dimension == null || dimension.getPath().isEmpty()) {
            throw new ToolNotAvailableException("saved playerdata has no valid last position/dimension");
        }
        List<WorldReader.Slot> slots = new ArrayList<>();
        var occupied = new java.util.BitSet(256);
        var inventory = data.getList("Inventory", Tag.TAG_COMPOUND);
        for (int i = 0; i < inventory.size(); i++) {
            CompoundTag stack = inventory.getCompound(i);
            var item = ResourceLocation.tryParse(stack.getString("id"));
            int count = stack.contains("count", Tag.TAG_ANY_NUMERIC) ? stack.getInt("count")
                    : stack.contains("Count", Tag.TAG_ANY_NUMERIC) ? stack.getInt("Count") : 1;
            int slot = Byte.toUnsignedInt(stack.getByte("Slot"));
            if (item == null || item.getPath().isEmpty() || count <= 0 || !stack.contains("Slot", Tag.TAG_BYTE)
                    || occupied.get(slot)) {
                continue;
            }
            occupied.set(slot);
            slots.add(new WorldReader.Slot(slot, null, new WorldReader.StackInfo(item.toString(), count, null, null)));
        }
        double health = data.getDouble("Health");
        return new WorldReader.OfflinePlayer(uuid.toString(), dimension.toString(), pos.getDouble(0), pos.getDouble(1),
                pos.getDouble(2), seen, data.contains("Health", Tag.TAG_ANY_NUMERIC) && Double.isFinite(health) ? health : null,
                data.contains("XpLevel", Tag.TAG_ANY_NUMERIC) ? data.getInt("XpLevel") : null,
                slots, data.getList("EnderItems", Tag.TAG_COMPOUND).size(), spawn(data), stats.playTimeTicks(),
                stats.deaths());
    }

    /** The saved respawn point (SpawnX/Y/Z and SpawnDimension), or null when none is saved. */
    private static WorldReader.Spawn spawn(CompoundTag data) {
        if (!data.contains("SpawnX", Tag.TAG_ANY_NUMERIC) || !data.contains("SpawnY", Tag.TAG_ANY_NUMERIC)
                || !data.contains("SpawnZ", Tag.TAG_ANY_NUMERIC)) {
            return null;
        }
        String dim = data.contains("SpawnDimension", Tag.TAG_STRING) ? data.getString("SpawnDimension")
                : "minecraft:overworld";
        var id = ResourceLocation.tryParse(dim);
        return id == null ? null : new WorldReader.Spawn(id.toString(), data.getInt("SpawnX"), data.getInt("SpawnY"),
                data.getInt("SpawnZ"));
    }
}
