package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.mod.StevesMcpMod;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackStorage;
import net.p3pp3rf1y.sophisticatedbackpacks.init.ModItems;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;

@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BackpackReadGameTests {
    private BackpackReadGameTests() {
    }

    @GameTest(template = "empty")
    public static void backpackReadsNeitherWriteComponentsNorCreateContents(GameTestHelper helper) throws Exception {
        if (ModList.get().isLoaded("sophisticatedbackpacks")) {
            Scene.check(helper);
        }
        helper.succeed();
    }

    // Only loaded and linked when the optional mod is present.
    private static final class Scene {
        private static void check(GameTestHelper helper) throws IllegalAccessException {
            var server = helper.getLevel().getServer();
            var reader = new SophisticatedBackpackReader(server);
            var stack = new ItemStack(ModItems.BACKPACK.get());
            var unopened = stack.copy();
            helper.assertTrue(!reader.describe("inventory", 0, stack, false).opened(), "unopened backpack");
            helper.assertTrue(ItemStack.matches(unopened, stack), "unopened backpack components changed");

            var id = UUID.randomUUID();
            stack.set(ModCoreDataComponents.STORAGE_UUID.get(), id);
            var withId = stack.copy();
            var missing = reader.describe("inventory", 0, stack, false);
            helper.assertTrue("backpack contents missing".equals(missing.error()), "missing contents: " + missing);
            helper.assertTrue(BackpackContents.get(server, id) == null, "read created a storage entry");
            helper.assertTrue(ItemStack.matches(withId, stack), "backpack with missing contents changed");

            // Seed the same NBT shape the pinned mod persists, including a count > 64.
            var storage = BackpackStorage.get();
            var contents = new CompoundTag();
            var inventory = new CompoundTag();
            inventory.putInt("Size", 27);
            var items = new ListTag();
            var item = new CompoundTag();
            item.putInt("Slot", 3);
            item.putString("id", "minecraft:gold_ingot");
            item.putInt("count", 500);
            items.add(item);
            inventory.put("Items", items);
            contents.put("inventory", inventory);
            storage.setBackpackContents(id, contents);
            try {
                var saved = contents.copy();
                var opened = reader.describe("inventory", 0, stack, false);
                helper.assertTrue(opened.opened() && opened.error() == null && opened.stacks().size() == 1,
                        "could not read existing backpack: " + opened);
                helper.assertTrue(opened.stacks().getFirst().slot() == 3 && opened.stacks().getFirst().count() == 500,
                        "lost persisted slot/count: " + opened);
                helper.assertTrue(saved.equals(BackpackContents.get(server, id)), "persisted contents changed");
                helper.assertTrue(ItemStack.matches(withId, stack), "opened backpack components changed");
            } finally {
                storage.removeBackpackContents(id);
            }
        }
    }
}
