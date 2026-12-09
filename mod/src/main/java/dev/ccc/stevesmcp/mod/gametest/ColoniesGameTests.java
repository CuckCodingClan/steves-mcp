package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.colonies.ColoniesTools;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import dev.ccc.stevesmcp.mod.integration.colonies.ColoniesIntegration;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * One smoke test for the MineColonies group. Building a colony in a GameTest is impractical (see the research
 * notes), so this only checks that, with MineColonies loaded and no colonies on the test server,
 * {@code colony_list} answers an empty page without error. The unit tests of {@code ColoniesTools} cover the rest.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ColoniesGameTests {

    private ColoniesGameTests() {
    }

    @GameTest(template = "empty")
    public static void colonyListIsEmptyWithoutColonies(GameTestHelper helper) {
        if (!ModList.get().isLoaded("minecolonies")) {
            helper.succeed();
            return;
        }
        ToolGroup group = new ColoniesIntegration().create(helper.getLevel().getServer());
        Map<String, Object> answer = group.call("colony_list", ToolArgs.of(Map.of(), ColoniesTools.COLONY_LIST));
        if (!Integer.valueOf(0).equals(answer.get("total")) || !((java.util.List<?>) answer.get("items")).isEmpty()) {
            helper.fail("expected no colonies, got " + answer);
            return;
        }
        helper.succeed();
    }
}
