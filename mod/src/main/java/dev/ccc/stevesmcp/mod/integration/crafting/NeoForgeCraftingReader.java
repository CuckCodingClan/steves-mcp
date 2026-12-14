package dev.ccc.stevesmcp.mod.integration.crafting;

import dev.ccc.stevesmcp.core.port.crafting.CraftingReader;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Query;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.core.tool.storage.StorageTools;
import dev.ccc.stevesmcp.mod.integration.ae2.Ae2CraftStock;
import dev.ccc.stevesmcp.mod.integration.refinedstorage.RsCraftStock;
import dev.ccc.stevesmcp.mod.integration.storage.StorageSearchIntegration;
import dev.ccc.stevesmcp.mod.integration.world.WorldIntegration;
import dev.ccc.stevesmcp.mod.storage.ItemMatcher;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;

/** Recipes from the world group's index; stock from AE2, RS, a player inventory or the storage search. Read-only. */
final class NeoForgeCraftingReader implements CraftingReader {
    private static final int MAX_SCANS = 24;
    private final MinecraftServer server;
    private ToolGroup storage;
    private int scans;

    NeoForgeCraftingReader(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public WorldReader.RecipePage recipes(String item, int limit) {
        scans = 0;
        return WorldIntegration.findRecipes(server, item, limit);
    }

    private ServerLevel level(BlockPosition pos) {
        ResourceLocation id = ResourceLocation.tryParse(pos.dimension());
        ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null) {
            throw new ToolNotAvailableException("Unknown dimension " + pos.dimension() + "; check server_info");
        }
        return level;
    }

    @Override
    public BlockPosition playerPosition(String player) {
        var online = server.getPlayerList().getPlayerByName(player);
        if (online == null) {
            throw new ToolNotAvailableException("Player is not online; check list_players");
        }
        BlockPos p = online.blockPosition();
        return new BlockPosition(online.serverLevel().dimension().location().toString(), p.getX(), p.getY(), p.getZ());
    }

    @Override
    public boolean isLoaded(BlockPosition pos) {
        return level(pos).getChunkSource().getChunkNow(pos.x() >> 4, pos.z() >> 4) != null;
    }

    @Override
    public String networkKind(BlockPosition pos) {
        BlockPos at = new BlockPos(pos.x(), pos.y(), pos.z());
        if (ModList.get().isLoaded("ae2") && ae2(level(pos), at)) {
            return "ae2";
        }
        if (ModList.get().isLoaded("refinedstorage") && rs(pos)) {
            return "rs";
        }
        throw new ToolNotAvailableException("No AE2 or Refined Storage network block at " + pos.x() + " " + pos.y()
                + " " + pos.z() + "; find one with list_networks, or use player or source=around");
    }

    private static boolean ae2(ServerLevel level, BlockPos at) {
        return Ae2CraftStock.isNetwork(level, at);
    }

    private boolean rs(BlockPosition pos) {
        return RsCraftStock.isNetwork(server, pos);
    }

    private static List<Item> items(List<String> ids, List<String> tags, boolean useTags) {
        Set<Item> out = new LinkedHashSet<>();
        for (String id : ids) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null) {
                BuiltInRegistries.ITEM.getOptional(rl).ifPresent(out::add);
            }
        }
        if (useTags) {
            for (String tag : tags) {
                out.addAll(ItemMatcher.of(new Query(null, tag)).items());
            }
        }
        return new ArrayList<>(out);
    }

    @Override
    public Have have(Source source, List<String> ids, List<String> tags) {
        // The id list is complete unless the ingredient had more alternatives than the mapper lists; the tags
        // then say what else counts. Callers pass tags whenever the ingredient has them.
        boolean useTags = !tags.isEmpty();
        List<Item> items = items(ids, tags, useTags);
        return switch (source.kind()) {
            case PLAYER -> new Have(player(source.player(), items), null, false);
            case AROUND -> around(source, ids, tags);
            default -> network(source.pos(), items);
        };
    }

    private Have network(BlockPosition pos, List<Item> items) {
        long[] r = "ae2".equals(networkKind(pos)) ? Ae2CraftStock.stock(server, pos, items)
                : RsCraftStock.stock(server, pos, items);
        return new Have(r[0], r[1] == 1, items.size() >= 256);
    }

    private long player(String name, List<Item> items) {
        var player = server.getPlayerList().getPlayerByName(name);
        if (player == null) {
            throw new ToolNotAvailableException("Player is not online; check list_players");
        }
        var wanted = Set.copyOf(items);
        long n = 0;
        var inv = player.getInventory();
        for (var list : List.of(inv.items, inv.offhand)) {
            for (var stack : list) {
                if (!stack.isEmpty() && wanted.contains(stack.getItem())) {
                    n += stack.getCount();
                }
            }
        }
        return n;
    }

    @SuppressWarnings("unchecked")
    private Have around(Source source, List<String> ids, List<String> tags) {
        if (storage == null) {
            storage = new StorageSearchIntegration().create(server);
        }
        List<Map<String, Object>> queries = new ArrayList<>();
        if (!tags.isEmpty()) {
            tags.forEach(t -> queries.add(Map.of("tag", t)));
        } else {
            ids.forEach(i -> queries.add(Map.of("item", i)));
        }
        long total = 0;
        boolean approximate = false;
        for (var query : queries) {
            if (scans++ >= MAX_SCANS) {
                return new Have(total, null, true);
            }
            Map<String, Object> raw = new HashMap<>(query);
            raw.put("x", source.pos().x());
            raw.put("y", source.pos().y());
            raw.put("z", source.pos().z());
            raw.put("dimension", source.pos().dimension());
            raw.put("radius", source.radius());
            raw.put("limit", 1);
            var out = storage.call(StorageTools.FIND.name(), ToolArgs.of(raw, StorageTools.FIND));
            total += out.get("total") instanceof Number n ? n.longValue() : 0;
            approximate |= Boolean.TRUE.equals(out.get("approximate"));
        }
        return new Have(total, null, approximate);
    }
}
