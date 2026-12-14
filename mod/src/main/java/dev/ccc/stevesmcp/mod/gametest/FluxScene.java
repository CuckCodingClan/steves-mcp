package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.core.tool.flux.FluxTools;
import dev.ccc.stevesmcp.mod.integration.flux.FluxIntegration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import sonar.fluxnetworks.register.RegistryBlocks;

/** The Flux Networks scenes. Only reached behind the {@code ModList} check in {@link FluxGameTests}. */
final class FluxScene {

    private static final BlockPos POS = new BlockPos(1, 2, 1);

    private FluxScene() {
    }

    private static ToolGroup group(GameTestHelper helper) {
        return new FluxIntegration().create(helper.getLevel().getServer());
    }

    static void listNetworks(GameTestHelper helper) {
        Map<String, Object> out = group(helper).call(FluxTools.LIST_NETWORKS.name(),
                ToolArgs.of(Map.of(), FluxTools.LIST_NETWORKS));
        helper.assertTrue(out.get("items") instanceof List<?>, "no items list: " + out);
        helper.assertTrue(out.get("total") instanceof Integer, "no total: " + out);
        helper.assertTrue(Boolean.TRUE.equals(out.get("untrusted")), "not marked untrusted: " + out);
        helper.succeed();
    }

    private static Map<String, Object> infoAt(GameTestHelper helper) {
        BlockPos abs = helper.absolutePos(POS);
        Map<String, Object> raw = new HashMap<>();
        raw.put("x", abs.getX());
        raw.put("y", abs.getY());
        raw.put("z", abs.getZ());
        raw.put("dimension", helper.getLevel().dimension().location().toString());
        return group(helper).call(FluxTools.NETWORK_INFO.name(), ToolArgs.of(raw, FluxTools.NETWORK_INFO));
    }

    static void unconnectedPlug(GameTestHelper helper) {
        helper.setBlock(POS, RegistryBlocks.FLUX_PLUG.get().defaultBlockState());
        expectError(helper, "not connected");
    }

    static void nonFluxBlock(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.STONE);
        expectError(helper, "no Flux Networks block");
    }

    private static void expectError(GameTestHelper helper, String text) {
        try {
            Map<String, Object> out = infoAt(helper);
            throw new GameTestAssertException("expected an error containing '" + text + "', got " + out);
        } catch (ToolNotAvailableException e) {
            helper.assertTrue(e.getMessage().contains(text), "wrong message: " + e.getMessage());
        }
        helper.succeed();
    }
}
