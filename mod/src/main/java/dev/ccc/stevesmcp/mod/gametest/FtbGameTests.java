package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ftb.FtbChunksTools;
import dev.ccc.stevesmcp.core.tool.ftb.FtbTeamsTools;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import dev.ccc.stevesmcp.mod.integration.ftb.FtbChunksIntegration;
import dev.ccc.stevesmcp.mod.integration.ftb.FtbTeamsIntegration;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * GameTests for the FTB tools that need no real player: a server team made in test code is found by
 * {@code ftb_list_teams} and {@code ftb_team}, and {@code ftb_claim_at} on an unclaimed chunk says so. Every test
 * passes at once when its mod is not loaded; FTB classes are only touched from {@link FtbTestScenes}.
 *
 * <p>Teams, claims and quest progress of real players need a login (PLAYER_JOIN), which a GameTest cannot fire,
 * and ftb_claim_at on a claimed chunk and the quest tools are not covered here (quests: unit tests with a fake reader).
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FtbGameTests {

    private FtbGameTests() {
    }

    @GameTest(template = "empty")
    public static void ftbListTeamsFindsServerTeam(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ftbteams")) {
            helper.succeed();
            return;
        }
        FtbTestScenes.serverTeamIsListed(helper);
    }

    @GameTest(template = "empty")
    public static void ftbClaimAtUnclaimedChunk(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ftbchunks")) {
            helper.succeed();
            return;
        }
        FtbTestScenes.unclaimedChunk(helper);
    }

    /** Holds every reference to FTB classes; only loaded after the {@code ModList} checks above. */
    private static final class FtbTestScenes {

        static void serverTeamIsListed(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            String name = "McpTest" + Long.toHexString(System.nanoTime());
            dev.ftb.mods.ftbteams.api.Team team;
            try {
                // Creating a team is a write; it is allowed in test code only. There is no API to delete it.
                team = dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().getManager()
                        .createServerTeam(server.createCommandSourceStack(), name, "test", null);
            } catch (Exception e) {
                helper.fail("could not create the server team: " + e);
                return;
            }
            ToolGroup group = new FtbTeamsIntegration().create(server);
            Map<String, Object> list = call(group, FtbTeamsTools.LIST_TEAMS, Map.of("search", name));
            List<?> items = (List<?>) list.get("items");
            helper.assertTrue(items.size() == 1, "expected one team named " + name + ", got " + items);
            Map<?, ?> found = (Map<?, ?>) items.get(0);
            helper.assertTrue(team.getId().toString().equals(found.get("id")), "wrong team id: " + found);
            helper.assertTrue("server".equals(found.get("type")), "not a server team: " + found);
            helper.assertTrue(found.get("owner") == null, "a server team has no owner: " + found);
            Map<String, Object> one = call(group, FtbTeamsTools.TEAM, Map.of("team", team.getId().toString()));
            helper.assertTrue(name.equals(one.get("name")), "ftb_team returned " + one);
            helper.succeed();
        }

        static void unclaimedChunk(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            ToolGroup group = new FtbChunksIntegration().create(server);
            // Far from anything: chunk (1000000, 1000000) is never claimed in a test world.
            Map<String, Object> out = call(group, FtbChunksTools.CLAIM_AT,
                    Map.of("x", 16_000_000, "y", 64, "z", 16_000_000));
            helper.assertTrue(Boolean.FALSE.equals(out.get("claimed")), "expected claimed:false, got " + out);
            helper.assertTrue(Boolean.FALSE.equals(out.get("force_loaded")), "expected force_loaded:false: " + out);
            helper.succeed();
        }

        private static Map<String, Object> call(ToolGroup group, ToolDescriptor tool, Map<String, Object> args) {
            return group.call(tool.name(), ToolArgs.of(args, tool));
        }
    }
}
