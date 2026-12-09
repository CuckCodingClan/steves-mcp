package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.mod.StevesMcpMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * AE2 tools against a real network built in the test: creative energy cell, cable, drive with a 64k item cell, items
 * inserted through the storage service once the grid has booted. Without AE2 loaded every test passes at once; all
 * AE2 classes live in {@link Ae2Scene}, which is only reached behind the {@code ModList} check.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class Ae2GameTests {

    private Ae2GameTests() {
    }

    private static boolean ae2Loaded() {
        return ModList.get().isLoaded("ae2");
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void ae2NetworkInfo(GameTestHelper helper) {
        if (!ae2Loaded()) {
            helper.succeed();
            return;
        }
        Ae2Scene.networkInfo(helper);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void ae2ListItems(GameTestHelper helper) {
        if (!ae2Loaded()) {
            helper.succeed();
            return;
        }
        Ae2Scene.listItems(helper);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void ae2GetItem(GameTestHelper helper) {
        if (!ae2Loaded()) {
            helper.succeed();
            return;
        }
        Ae2Scene.getItem(helper);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void ae2QuartzFiberUsesCableGrid(GameTestHelper helper) {
        if (ae2Loaded()) Ae2Scene.quartzFiberUsesCableGrid(helper);
        else helper.succeed();
    }

    @GameTest(template = "empty")
    public static void ae2NoNetwork(GameTestHelper helper) {
        if (!ae2Loaded()) {
            helper.succeed();
            return;
        }
        Ae2Scene.noNetwork(helper);
    }
}
