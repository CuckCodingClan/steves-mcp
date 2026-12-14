package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.performance.PerformanceTools;
import dev.ccc.stevesmcp.mod.integration.performance.PerformanceIntegration;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** tick_report called directly on the test server: three pigs must show up in the entity counts. */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PerformanceGameTests {

    private PerformanceGameTests() {
    }

    @SuppressWarnings("unchecked")
    @GameTest(template = "empty")
    public static void tickReportCountsPigs(GameTestHelper helper) {
        for (int i = 0; i < 3; i++) {
            helper.spawn(EntityType.PIG, new BlockPos(1, 2, 1));
        }
        var group = new PerformanceIntegration().create(helper.getLevel().getServer());
        Map<String, Object> out = group.call("tick_report", ToolArgs.of(Map.of(), PerformanceTools.TICK_REPORT));
        String dimension = helper.getLevel().dimension().location().toString();
        List<Map<String, Object>> dims = (List<Map<String, Object>>) out.get("dimensions");
        Map<String, Object> mine = dims.stream().filter(d -> dimension.equals(d.get("dimension"))).findFirst()
                .orElse(null);
        if (mine == null) {
            helper.fail("dimension " + dimension + " missing from tick_report");
            return;
        }
        long pigs = 0;
        for (Map<String, Object> t : (List<Map<String, Object>>) mine.get("top_entities")) {
            if ("minecraft:pig".equals(t.get("type"))) {
                pigs = ((Number) t.get("count")).longValue();
            }
        }
        if (pigs < 3) {
            helper.fail("expected >= 3 minecraft:pig in tick_report, got " + pigs + ": " + mine);
            return;
        }
        if (((Number) mine.get("loaded_chunks")).intValue() < 1 || !out.containsKey("top_chunks")) {
            helper.fail("no loaded chunks or top_chunks in " + out);
            return;
        }
        helper.succeed();
    }
}
