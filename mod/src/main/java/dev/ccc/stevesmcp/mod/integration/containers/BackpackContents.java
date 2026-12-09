package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.port.Skipped;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackStorage;
import net.p3pp3rf1y.sophisticatedcore.util.CodecHelper;

/** Read-only access to the persisted format of Sophisticated Backpacks 3.25.78. */
final class BackpackContents {
    private static final String DATA_NAME = "sophisticatedbackpacks";
    private static final SavedData.Factory<BackpackStorage> LOAD_ONLY = new SavedData.Factory<>(
            () -> { throw new IllegalStateException("backpack storage must not be created by a read"); },
            BackpackStorage::load, null);
    private static final Field CONTENTS = contentsField();

    private BackpackContents() {
    }

    private static Field contentsField() {
        try {
            Field field = BackpackStorage.class.getDeclaredField("backpackContents");
            return Map.class.isAssignableFrom(field.getType()) && field.trySetAccessible() ? field : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    static CompoundTag get(MinecraftServer server, UUID id) throws IllegalAccessException {
        if (CONTENTS == null) {
            throw new IllegalStateException("backpack contents map unavailable");
        }
        // BackpackStorage.get() uses computeIfAbsent. Only ask Minecraft to load an existing save.
        BackpackStorage storage = server.overworld().getDataStorage().get(LOAD_ONLY, DATA_NAME);
        if (storage == null) {
            return null;
        }
        return (CompoundTag) ((Map<?, ?>) CONTENTS.get(storage)).get(id);
    }

    /** Decode stacks, not live wrappers/handlers; the storage codec preserves counts above 64. */
    static Map<Integer, ItemStack> stacks(CompoundTag inventory, int slots, boolean oversized,
                                         HolderLookup.Provider registries) {
        var result = new TreeMap<Integer, ItemStack>();
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        var codec = oversized ? CodecHelper.OVERSIZED_ITEM_STACK_CODEC : ItemStack.CODEC;
        for (Tag entry : inventory.getList("Items", Tag.TAG_COMPOUND)) {
            try {
                CompoundTag stackTag = (CompoundTag) entry;
                int slot = stackTag.getInt("Slot");
                if (slot < 0 || slot >= slots) {
                    continue;
                }
                ItemStack stack = codec.parse(ops, entry).getOrThrow();
                if (!stack.isEmpty()) {
                    result.put(slot, stack);
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return result;
    }
}
