package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.mod.StevesMcpMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Waystones tools against waystones placed without a player (through the mod's own API, as world generation does).
 * Without Waystones loaded every test passes at once; all Waystones classes live in {@link WaystonesScene}.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaystonesGameTests {

    private WaystonesGameTests() {
    }

    private static boolean loaded() {
        return ModList.get().isLoaded("waystones");
    }

    @GameTest(template = "empty", batch = "waystones")
    public static void waystonesListAndNearest(GameTestHelper helper) {
        if (!loaded()) {
            helper.succeed();
            return;
        }
        WaystonesScene.listAndNearest(helper);
    }
}
