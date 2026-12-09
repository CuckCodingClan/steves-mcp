package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.mod.StevesMcpMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Mekanism tools against real blocks: a basic bin holding 3000 cobblestone, a basic energy cube with energy, and
 * a plain block (not Mekanism). QIO is covered by the unit tests with a fake reader; a QIO GameTest needs a
 * frequency, a drive and ticks, and the recipe in the research is not confident enough. Without Mekanism loaded
 * every test passes at once; all Mekanism classes live in {@link MekanismScene}.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekanismGameTests {

    private MekanismGameTests() {
    }

    private static boolean mekanismLoaded() {
        return ModList.get().isLoaded("mekanism");
    }

    @GameTest(template = "empty")
    public static void mekReadBin(GameTestHelper helper) {
        if (!mekanismLoaded()) {
            helper.succeed();
            return;
        }
        MekanismScene.readBin(helper);
    }

    @GameTest(template = "empty")
    public static void mekReadEnergyCube(GameTestHelper helper) {
        if (!mekanismLoaded()) {
            helper.succeed();
            return;
        }
        MekanismScene.readEnergyCube(helper);
    }

    @GameTest(template = "empty")
    public static void mekReadNonMekanismBlock(GameTestHelper helper) {
        if (!mekanismLoaded()) {
            helper.succeed();
            return;
        }
        MekanismScene.readNonMekanismBlock(helper);
    }
}
