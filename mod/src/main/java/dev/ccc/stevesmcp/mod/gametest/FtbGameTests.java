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
 * Claims and quest progress use server-team fixtures rather than a real player login. The fixtures
 * are created only in the temporary GameTest world.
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

    @GameTest(template = "empty")
    public static void ftbTeamClaimsPaginatesRealClaims(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ftbchunks")) {
            helper.succeed();
            return;
        }
        FtbTestScenes.realClaims(helper);
    }

    @GameTest(template = "empty")
    public static void ftbQuestProgressCountsOptionalAndFiltersLocked(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ftbquests")) {
            helper.succeed();
            return;
        }
        FtbQuestTestScene.progress(helper);
    }

    /** Holds the Teams and Chunks references behind the {@code ModList} checks above. */
    static final class FtbTestScenes {

        static dev.ftb.mods.ftbteams.api.Team createServerTeam(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            String name = "McpTest" + Long.toHexString(System.nanoTime());
            try {
                // Creating a team is a write; it is allowed in test code only.
                return dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().getManager()
                        .createServerTeam(server.createCommandSourceStack(), name, "test", null);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new IllegalStateException("could not create the server team", e);
            }
        }

        static void serverTeamIsListed(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            var team = createServerTeam(helper);
            var name = team.getProperty(dev.ftb.mods.ftbteams.api.property.TeamProperties.DISPLAY_NAME);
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

        static void realClaims(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            var source = server.createCommandSourceStack();
            var dimension = helper.getLevel().dimension();
            var first = new dev.ftb.mods.ftblibrary.math.ChunkDimPos(dimension, -1_000_000, 1_000_000);
            var second = new dev.ftb.mods.ftblibrary.math.ChunkDimPos(dimension, -999_999, 1_000_000);
            var manager = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api().getManager();
            var data = manager.getOrCreateData(createServerTeam(helper));
            try {
                helper.assertTrue(data.claim(source, second, false).isSuccess(), "could not create second test claim");
                helper.assertTrue(data.claim(source, first, false).isSuccess(), "could not create first test claim");
                var group = new FtbChunksIntegration().create(server);
                String id = data.getTeam().getId().toString();
                Map<String, Object> summary = call(group, FtbChunksTools.TEAM_CLAIMS, Map.of("team", id));
                helper.assertTrue(Integer.valueOf(2).equals(summary.get("claimed_total")), "wrong total: " + summary);
                helper.assertTrue(!summary.containsKey("chunks"), "summary should omit chunk rows");
                Map<?, ?> dim = (Map<?, ?>) ((List<?>) summary.get("dimensions")).getFirst();
                Map<?, ?> bounds = (Map<?, ?>) dim.get("bounds");
                helper.assertTrue(Integer.valueOf(-16_000_000).equals(bounds.get("min_block_x")), "wrong bounds: " + bounds);
                Map<String, Object> page = call(group, FtbChunksTools.TEAM_CLAIMS,
                        Map.of("team", id, "detail", true, "limit", 1));
                Map<?, ?> row = (Map<?, ?>) ((List<?>) page.get("chunks")).getFirst();
                helper.assertTrue(Boolean.TRUE.equals(page.get("has_more")), "should have another page: " + page);
                helper.assertTrue(Integer.valueOf(first.x()).equals(row.get("chunk_x")), "wrong first row: " + row);
                var claim = call(group, FtbChunksTools.CLAIM_AT, Map.of("x", first.x() * 16, "z", first.z() * 16,
                        "dimension", dimension.location().toString()));
                helper.assertTrue(id.equals(((Map<?, ?>) claim.get("team")).get("id")), "wrong claim owner: " + claim);
            } finally {
                data.unclaim(source, first, false, false);
                data.unclaim(source, second, false, false);
            }
            helper.succeed();
        }

        private static Map<String, Object> call(ToolGroup group, ToolDescriptor tool, Map<String, Object> args) {
            return group.call(tool.name(), ToolArgs.of(args, tool));
        }
    }
}
