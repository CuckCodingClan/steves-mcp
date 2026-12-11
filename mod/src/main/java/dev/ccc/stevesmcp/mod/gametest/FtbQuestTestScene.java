package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ftb.FtbQuestsTools;
import dev.ccc.stevesmcp.mod.integration.ftb.FtbQuestsIntegration;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import java.util.Date;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;

/** Only loaded when FTB Quests is present. */
final class FtbQuestTestScene {
    private FtbQuestTestScene() {
    }

    static void progress(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var file = ServerQuestFile.INSTANCE;
        var team = FtbGameTests.FtbTestScenes.createServerTeam(helper);
        var id = team.getId();
        var chapter = new Chapter(file.newID(), file, file.getDefaultChapterGroup(), "mcp-test");
        chapter.onCreated();
        chapter.setRawTitle("MCP test chapter");
        try {
            var done = new Quest(file.newID(), chapter);
            done.onCreated();
            done.setRawTitle("First step");
            var ready = new Quest(file.newID(), chapter);
            var settings = new CompoundTag();
            settings.putBoolean("optional", true);
            ready.readData(settings, server.registryAccess());
            ready.onCreated();
            ready.setRawTitle("&aOptional step");
            ready.addDependency(done);
            var locked = new Quest(file.newID(), chapter);
            locked.onCreated();
            locked.setRawTitle("Locked step");
            locked.addDependency(ready);
            file.clearCachedData();

            var group = new FtbQuestsIntegration().create(server);
            var args = Map.<String, Object>of("team", id.toString(), "chapter", chapter.getCodeString());
            var beforeRead = file.getNullableTeamData(id);
            var untouched = call(group, FtbQuestsTools.QUEST_PROGRESS, args);
            helper.assertTrue(Boolean.valueOf(beforeRead != null).equals(untouched.get("has_progress")),
                    "has_progress must reflect the existing FTB record: " + untouched);
            helper.assertTrue(file.getNullableTeamData(id) == beforeRead, "reading created or replaced quest progress data");
            helper.assertTrue(Integer.valueOf(0).equals(chapterRow(untouched).get("percent")),
                    "team without completions must be at 0%: " + untouched);
            helper.assertTrue(Integer.valueOf(1).equals(chapterRow(untouched).get("open_total")),
                    "only the quest without dependencies is ready for a new team: " + untouched);

            file.getOrCreateTeamData(team).setCompleted(done.getId(), new Date());
            var progress = call(group, FtbQuestsTools.QUEST_PROGRESS, args);
            var row = chapterRow(progress);
            helper.assertTrue(Integer.valueOf(1).equals(row.get("completed")), "wrong completed count: " + row);
            helper.assertTrue(Integer.valueOf(3).equals(row.get("total")), "optional quest missing from total: " + row);
            helper.assertTrue(Integer.valueOf(33).equals(row.get("percent")), "percentage should use the same quests: " + row);
            helper.assertTrue(Integer.valueOf(1).equals(row.get("optional_total")), "wrong optional count: " + row);
            helper.assertTrue(Integer.valueOf(1).equals(row.get("open_total")), "locked quest counted as ready: " + row);
            var first = (Map<?, ?>) ((List<?>) row.get("open_quests")).getFirst();
            helper.assertTrue(ready.getCodeString().equals(first.get("id")), "wrong next quest: " + first);
            helper.assertTrue("Optional step".equals(first.get("title")), "wrong cleaned title: " + first);
            helper.assertTrue(Boolean.TRUE.equals(progress.get("untrusted")), "missing untrusted flag");

            var all = call(group, FtbQuestsTools.QUEST_PROGRESS, Map.of("team", id.toString(),
                    "chapter", chapter.getCodeString(), "only_available", false));
            var open = (List<?>) chapterRow(all).get("open_quests");
            helper.assertTrue(open.size() == 2, "expected ready and locked quests: " + open);
            helper.assertTrue(Boolean.FALSE.equals(((Map<?, ?>) open.getLast()).get("available")), "expected locked last: " + open);
            var detail = call(group, FtbQuestsTools.QUEST, Map.of("quest", locked.getCodeString()));
            var dependency = (Map<?, ?>) ((List<?>) detail.get("dependencies")).getFirst();
            helper.assertTrue(ready.getCodeString().equals(dependency.get("id")), "wrong dependency: " + dependency);
        } finally {
            var progress = file.getNullableTeamData(id);
            if (progress != null) {
                for (Quest quest : chapter.getQuests()) {
                    progress.setCompleted(quest.getId(), null);
                }
            }
            chapter.deleteSelf();
            file.clearCachedData();
        }
        helper.succeed();
    }

    private static Map<?, ?> chapterRow(Map<String, Object> progress) {
        return (Map<?, ?>) ((List<?>) progress.get("items")).getFirst();
    }

    private static Map<String, Object> call(ToolGroup group, ToolDescriptor tool, Map<String, Object> args) {
        return group.call(tool.name(), ToolArgs.of(args, tool));
    }
}
