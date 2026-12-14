package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.mod.StevesMcpMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Flux Networks tools. Networks need a player to be created, so the scenes only check that listing works and
 * that a plug without a network and a non-Flux block give the right errors. Without Flux Networks every test
 * passes at once; Flux classes live in {@link FluxScene}.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FluxGameTests {

    private FluxGameTests() {
    }

    private static boolean fluxLoaded() {
        return ModList.get().isLoaded("fluxnetworks");
    }

    @GameTest(template = "empty", batch = "flux")
    public static void fluxListNetworks(GameTestHelper helper) {
        if (!fluxLoaded()) {
            helper.succeed();
            return;
        }
        FluxScene.listNetworks(helper);
    }

    @GameTest(template = "empty", batch = "flux")
    public static void fluxInfoOnUnconnectedPlug(GameTestHelper helper) {
        if (!fluxLoaded()) {
            helper.succeed();
            return;
        }
        FluxScene.unconnectedPlug(helper);
    }

    @GameTest(template = "empty", batch = "flux")
    public static void fluxInfoOnNonFluxBlock(GameTestHelper helper) {
        if (!fluxLoaded()) {
            helper.succeed();
            return;
        }
        FluxScene.nonFluxBlock(helper);
    }
}
