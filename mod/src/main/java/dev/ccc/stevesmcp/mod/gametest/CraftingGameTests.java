package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.mod.StevesMcpMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** check_craft against a real AE2 network. Passes at once without AE2; the AE2 classes sit in CraftingAe2Scene. */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CraftingGameTests {

    private CraftingGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "crafting_ae2")
    public static void craftCheckSticksFromAe2Planks(GameTestHelper helper) {
        if (ModList.get().isLoaded("ae2")) {
            CraftingAe2Scene.sticksFromPlanks(helper);
        } else {
            helper.succeed();
        }
    }
}
