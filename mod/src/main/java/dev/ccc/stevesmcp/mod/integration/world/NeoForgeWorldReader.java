package dev.ccc.stevesmcp.mod.integration.world;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.world.OwnershipProvider;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;

/** Reads the game for the {@code world} tools. Server thread only. Never loads chunks, never changes anything. */
public final class NeoForgeWorldReader implements WorldReader {

    private final MinecraftServer server;
    private final RecipeIndex recipes;
    private final List<OwnershipProvider> owners;

    NeoForgeWorldReader(MinecraftServer server, RecipeIndex recipes, List<OwnershipProvider> owners) {
        this.server = server;
        this.recipes = recipes;
        this.owners = owners;
    }

    private ServerLevel level(String dimension) {
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        if (id == null) {
            throw new ToolArgException("not a dimension id: " + dimension);
        }
        ServerLevel level = server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, id));
        if (level == null) {
            throw new ToolNotAvailableException("dimension " + dimension
                    + " is not loaded; see server_info with all_dimensions=true");
        }
        return level;
    }

    private ServerPlayer player(String name) {
        var players = server.getPlayerList();
        ServerPlayer match = name.length() == 36 ? players.getPlayer(java.util.UUID.fromString(name))
                : players.getPlayerByName(name);
        if (match != null) {
            return match;
        }
        throw new ToolNotAvailableException("player " + name + " is not online; try get_offline_player for saved data");
    }

    @Override
    public OfflinePlayer getOfflinePlayer(String nameOrUuid) {
        return OfflinePlayerReader.read(server, nameOrUuid);
    }

    @Override
    public BlockPosition playerPosition(String name) {
        ServerPlayer p = player(name);
        BlockPos pos = p.blockPosition();
        return new BlockPosition(p.level().dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static PlayerSummary summary(ServerPlayer p) {
        return new PlayerSummary(p.getGameProfile().getName(), p.getUUID().toString(),
                p.level().dimension().location().toString(), p.getX(), p.getY(), p.getZ(),
                p.gameMode.getGameModeForPlayer().getName(), p.getHealth(), p.getFoodData().getFoodLevel());
    }

    @Override
    public List<PlayerSummary> listPlayers() {
        List<PlayerSummary> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            try {
                out.add(summary(p));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return out;
    }

    @Override
    public PlayerDetail getPlayer(String name) {
        ServerPlayer p = player(name);
        List<Effect> effects = new ArrayList<>();
        for (MobEffectInstance e : p.getActiveEffects()) {
            try {
                effects.add(new Effect(StackMapper.id(e.getEffect()), e.getAmplifier(), e.getDuration()));
            } catch (RuntimeException | LinkageError err) {
                Skipped.one(err);
            }
        }
        BlockPos respawn = p.getRespawnPosition();
        Spawn spawn = respawn == null ? null
                : new Spawn(p.getRespawnDimension().location().toString(), respawn.getX(), respawn.getY(),
                        respawn.getZ());
        ItemStack held = p.getMainHandItem();
        StackInfo heldInfo = null;
        try {
            heldInfo = held.isEmpty() ? null : StackMapper.map(held, false);
        } catch (RuntimeException | LinkageError e) {
            Skipped.one(e);
        }
        String biome = p.level().getBiome(p.blockPosition()).unwrapKey()
                .map(k -> k.location().toString()).orElse(null);
        BlockPos at = p.blockPosition();
        Ownership own = ownership(new BlockPosition(p.level().dimension().location().toString(), at.getX(),
                at.getY(), at.getZ()));
        return new PlayerDetail(summary(p), p.experienceLevel, effects, spawn, heldInfo, biome, own.owners());
    }

    @Override
    public List<NamedEntry> namedEntries(List<String> kinds) {
        return NamedEntries.all().stream().filter(e -> kinds.contains(e.kind())).toList();
    }

    @Override
    public Ownership ownership(BlockPosition pos) {
        ServerLevel level = level(pos.dimension());
        boolean loaded = level.hasChunk(pos.x() >> 4, pos.z() >> 4);
        Map<String, Object> merged = new java.util.LinkedHashMap<>();
        for (OwnershipProvider provider : owners) {
            try {
                provider.at(pos).ifPresent(merged::putAll);
            } catch (ToolNotAvailableException | RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Ownership(loaded, merged);
    }

    @Override
    public PlayerInventory getPlayerInventory(String name, boolean detail) {
        ServerPlayer p = player(name);
        var inv = p.getInventory();
        List<Slot> main = slots(inv.items, null, detail);
        List<Slot> armor = new ArrayList<>();
        EquipmentSlot[] order = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < order.length; i++) {
            ItemStack s = p.getItemBySlot(order[i]);
            if (!s.isEmpty()) {
                try {
                    armor.add(new Slot(i, order[i].getName(), StackMapper.map(s, detail)));
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
        }
        List<Slot> offhand = slots(inv.offhand, null, detail);
        List<Slot> ender = slots(p.getEnderChestInventory(), detail);
        List<Slot> curios = null;
        if (ModList.get().isLoaded("curios")) {
            // Separate class: only loaded when Curios is there.
            try {
                curios = CuriosSlots.read(p, detail);
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
                curios = List.of();
            }
        }
        return new PlayerInventory(p.getGameProfile().getName(), main, armor, offhand, ender, curios);
    }

    private static List<Slot> slots(List<ItemStack> stacks, String label, boolean detail) {
        List<Slot> out = new ArrayList<>();
        for (int i = 0; i < stacks.size(); i++) {
            if (!stacks.get(i).isEmpty()) {
                try {
                    out.add(new Slot(i, label, StackMapper.map(stacks.get(i), detail)));
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
        }
        return out;
    }

    private static List<Slot> slots(Container c, boolean detail) {
        List<Slot> out = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (!c.getItem(i).isEmpty()) {
                try {
                    out.add(new Slot(i, null, StackMapper.map(c.getItem(i), detail)));
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
        }
        return out;
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Page<String> listRegistry(String registryId, String search, int offset, int limit) {
        ResourceLocation id = ResourceLocation.tryParse(registryId);
        Registry<?> registry = id == null ? null : BuiltInRegistries.REGISTRY.get(id);
        if (registry == null) {
            // dynamic registries (biomes, enchantments, ...) live in the server's registry access
            registry = id == null ? null
                    : server.registryAccess().registry(ResourceKey.createRegistryKey(id)).orElse(null);
        }
        if (registry == null) {
            throw new ToolArgException("unknown registry: " + registryId);
        }
        String needle = search == null ? "" : search.toLowerCase(Locale.ROOT);
        List<String> ids = new ArrayList<>();
        for (ResourceLocation key : ((Registry<?>) registry).keySet()) {
            String s = key.toString();
            if (needle.isEmpty() || s.contains(needle)) {
                ids.add(s);
            }
        }
        ids.sort(Comparator.naturalOrder());
        return Page.of(ids, offset, limit);
    }

    @Override
    public WorldState worldState(String dimension, boolean includeRules) {
        ServerLevel level = level(dimension);
        Map<String, String> rules = new java.util.TreeMap<>();
        if (includeRules) {
            GameRules gr = level.getGameRules();
            GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
                @Override
                public <T extends GameRules.Value<T>> void visit(GameRules.Key<T> key, GameRules.Type<T> type) {
                    rules.put(key.getId(), gr.getRule(key).serialize());
                }
            });
        }
        String weather = level.isThundering() ? "thunder" : level.isRaining() ? "rain" : "clear";
        return new WorldState(dimension, level.getGameTime(), level.getDayTime(), level.getDayTime() / 24000L,
                weather, level.getDifficulty().getKey(), rules);
    }

    @Override
    public BlockInfo getBlock(BlockPosition pos) {
        return BlockReader.get(level(pos.dimension()), pos);
    }

    @Override
    public BlockScan queryBlocks(String dimension, int x1, int y1, int z1, int x2, int y2, int z2, String block,
                                 int offset, int limit, boolean detail) {
        Block only = null;
        if (block != null) {
            ResourceLocation id = ResourceLocation.tryParse(block);
            only = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            if (only == null) {
                throw new ToolArgException("unknown block: " + block);
            }
        }
        return BlockReader.scan(level(dimension), x1, y1, z1, x2, y2, z2, only, offset, limit, detail, msg -> {
            throw new ToolNotAvailableException(msg);
        });
    }

    @Override
    public EntityScan listEntities(BlockPosition center, int radius, String type, int offset, int limit) {
        return BlockReader.entities(level(center.dimension()), center, radius, type, offset, limit);
    }

    @Override
    public RecipePage recipes(String item, String type, int offset, int limit) {
        return recipes.find(item, type, offset, limit);
    }
}
