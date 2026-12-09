package dev.ccc.stevesmcp.core.tool.ftb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.ftb.FtbQuestsReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FtbQuestsToolsTest {

    static final String Q1 = "00000000000000A1";
    static final String Q2 = "00000000000000A2";
    static final TeamRef CREW = FtbChunksToolsTest.CREW;

    static class FakeQuests implements FtbQuestsReader {
        boolean loaded = true;
        int manyMatches = 0;
        String lastChapter;
        boolean lastOnlyAvailable;
        int lastLimit;
        int lastMaxOpen;

        private void requireLoaded() {
            if (!loaded) {
                throw new ToolNotAvailableException("quests not loaded yet");
            }
        }

        @Override
        public ProgressReport progress(String teamId, String chapterQuery, int offset, int limit, int maxOpen,
                                       boolean onlyAvailable) {
            requireLoaded();
            lastChapter = chapterQuery;
            lastLimit = limit;
            lastOnlyAvailable = onlyAvailable;
            lastMaxOpen = maxOpen;
            if ("nochapter".equals(chapterQuery)) {
                throw new ToolNotAvailableException("no chapter matches");
            }
            var ready = new OpenQuest(Q2, "Forbidden \\& Arcanus", true, false);
            var locked = new OpenQuest("00000000000000A3", "Locked", false, false);
            var open = (onlyAvailable ? List.of(ready) : List.of(ready, locked));
            List<ChapterProgress> all = List.of(
                    new ChapterProgress("0000000000000C01", "&aChapter 1&r: &6Start", 1, 3, 1, open.size(),
                            open.stream().limit(maxOpen).toList()),
                    new ChapterProgress("0000000000000C02", "Second", 0, 0, 0, 0, List.of()));
            return new ProgressReport(true, 1, 3, Page.of(all, offset, limit));
        }

        @Override
        public Optional<QuestDetail> questById(String hexId) {
            requireLoaded();
            if (!hexId.equals(Q1) && !hexId.equals(Q2)) {
                return Optional.empty();
            }
            return Optional.of(new QuestDetail(hexId, "&6Gold\u0007 Quest", new Ref("0000000000000C01", "&aChapter 1"),
                    false, true,
                    List.of(new TaskView("00000000000000B1", "ftbquests:item", "10x Glowstone", 10)),
                    List.of(new RewardView("ftbquests:xp", "20 XP", false)),
                    List.of(new Ref(Q1, "&7First")), 7,
                    List.of(new CompletedBy(CREW.id(), "The Crew", 5L), new CompletedBy("x", null, 6L))));
        }

        @Override
        public QuestSearch searchQuests(String text, int max) {
            requireLoaded();
            String t = text.toLowerCase(Locale.ROOT);
            List<QuestHit> hits = new ArrayList<>();
            if (manyMatches > 0) {
                for (int i = 0; i < Math.min(manyMatches, max); i++) {
                    hits.add(new QuestHit(String.format("%016X", i), "&cQuest " + i, "&aChap"));
                }
                return new QuestSearch(hits, manyMatches > max);
            }
            if ("gold".contains(t) || t.contains("gold")) {
                hits.add(new QuestHit(Q1, "Gold", "Chapter 1"));
            }
            return new QuestSearch(hits, false);
        }

        @Override
        public List<TeamRef> findTeams(String query) {
            return FtbTeamsToolsTest.find(FtbChunksToolsTest.TEAMS, query);
        }

        @Override
        public List<TeamRef> findTeamsOfPlayer(String player) {
            return player.equalsIgnoreCase("alice") ? List.of(CREW) : List.of();
        }
    }

    private final FakeQuests reader = new FakeQuests();
    private final FtbQuestsTools tools = new FtbQuestsTools(reader);

    private Map<String, Object> call(ToolDescriptor tool, Map<String, Object> args) {
        return tools.call(tool.name(), ToolArgs.of(args, tool));
    }

    @Test
    void textPlainStripsCodesAndUnescapes() {
        assertEquals("Chapter 2: The ATM Star", FtbText.plain("&aChapter 2&r: &6The ATM Star"));
        assertEquals("Forbidden & Arcanus", FtbText.plain("Forbidden \\\\& Arcanus"));
        assertEquals("Forbidden & Arcanus", FtbText.plain("Forbidden \\& Arcanus"));
        assertEquals("", FtbText.plain(null));
        assertEquals("Bold", FtbText.plain("&l&oBold&R"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void progressShape() {
        Map<String, Object> out = call(FtbQuestsTools.QUEST_PROGRESS, Map.of("team", "the crew"));
        assertEquals(CREW.id(), ((Map<String, Object>) out.get("team")).get("id"));
        assertEquals(true, out.get("has_progress"));
        assertEquals(3, out.get("total_quests"));
        assertEquals(2, out.get("total"));
        assertEquals(true, out.get("untrusted"));
        List<Map<String, Object>> chapters = (List<Map<String, Object>>) out.get("items");
        assertEquals("Chapter 1: Start", chapters.get(0).get("title"));
        assertEquals(33, chapters.get(0).get("percent"));
        assertEquals(1, chapters.get(0).get("optional_total"));
        assertEquals(1, chapters.get(0).get("open_total"));
        assertEquals(false, chapters.get(0).get("open_truncated"));
        Map<String, Object> open = ((List<Map<String, Object>>) chapters.get(0).get("open_quests")).get(0);
        assertEquals("Forbidden & Arcanus", open.get("title"));
        assertEquals(true, open.get("available"));
        assertEquals(0, chapters.get(1).get("percent"));
        assertEquals(false, chapters.get(1).get("open_truncated"));
        assertEquals(5, reader.lastMaxOpen);
        assertEquals(10, reader.lastLimit);
        assertTrue(reader.lastOnlyAvailable);
    }

    @Test
    void progressCanIncludeLockedQuestsOrReturnCountsOnly() {
        Map<String, Object> out = call(FtbQuestsTools.QUEST_PROGRESS, Map.of("player", "Alice",
                "only_available", false, "open_per_chapter", 0));
        assertEquals(false, reader.lastOnlyAvailable);
        assertEquals(0, reader.lastMaxOpen);
        Map<?, ?> first = (Map<?, ?>) ((List<?>) out.get("items")).getFirst();
        assertEquals(2, first.get("open_total"));
        assertEquals(List.of(), first.get("open_quests"));
        assertEquals(true, first.get("open_truncated"));
        assertThrows(ToolArgException.class, () -> call(FtbQuestsTools.QUEST_PROGRESS,
                Map.of("player", "Alice", "open_per_chapter", 21)));
    }

    @Test
    void progressByPlayerChapterAndPaging() {
        Map<String, Object> out = call(FtbQuestsTools.QUEST_PROGRESS,
                Map.of("player", "Alice", "chapter", " Start ", "limit", 1));
        assertEquals("Start", reader.lastChapter);
        assertEquals(true, out.get("has_more"));
        assertEquals(1, ((List<?>) out.get("items")).size());
    }

    @Test
    void progressErrors() {
        assertThrows(ToolArgException.class, () -> call(FtbQuestsTools.QUEST_PROGRESS, Map.of()));
        assertThrows(ToolArgException.class,
                () -> call(FtbQuestsTools.QUEST_PROGRESS, Map.of("team", "a", "player", "b")));
        assertThrows(ToolArgException.class,
                () -> call(FtbQuestsTools.QUEST_PROGRESS, Map.of("team", "spawn", "chapter", " ")));
        assertThrows(ToolNotAvailableException.class,
                () -> call(FtbQuestsTools.QUEST_PROGRESS, Map.of("team", "spawn", "chapter", "nochapter")));
        assertThrows(ToolNotAvailableException.class,
                () -> call(FtbQuestsTools.QUEST_PROGRESS, Map.of("player", "nobody")));
    }

    @Test
    void notLoadedYet() {
        reader.loaded = false;
        ToolNotAvailableException e = assertThrows(ToolNotAvailableException.class,
                () -> call(FtbQuestsTools.QUEST_PROGRESS, Map.of("team", "spawn")));
        assertEquals("quests not loaded yet", e.getMessage());
        assertThrows(ToolNotAvailableException.class, () -> call(FtbQuestsTools.QUEST, Map.of("quest", Q1)));
        assertThrows(ToolNotAvailableException.class, () -> call(FtbQuestsTools.QUEST, Map.of("quest", "gold")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void questByHexIdAcceptsLowerCaseAndHash() {
        Map<String, Object> out = call(FtbQuestsTools.QUEST, Map.of("quest", "#00000000000000a1"));
        assertEquals(Q1, out.get("id"));
        assertEquals("Gold  Quest", out.get("title")); // BEL became a space
        assertEquals("Chapter 1", ((Map<String, Object>) out.get("chapter")).get("title"));
        assertEquals(true, out.get("repeatable"));
        assertEquals(1, ((List<?>) out.get("tasks")).size());
        assertEquals("First", ((Map<String, Object>) ((List<?>) out.get("dependencies")).get(0)).get("title"));
        assertEquals(7, out.get("completed_by_total"));
        assertEquals(true, out.get("completed_by_truncated"));
        List<Map<String, Object>> by = (List<Map<String, Object>>) out.get("completed_by");
        assertEquals("The Crew", by.get(0).get("team_name"));
        assertEquals(null, by.get(1).get("team_name"));
        assertEquals(true, out.get("untrusted"));
    }

    @Test
    void questByUnknownIdIsNotAvailable() {
        assertThrows(ToolNotAvailableException.class,
                () -> call(FtbQuestsTools.QUEST, Map.of("quest", "FFFFFFFFFFFFFFFF")));
    }

    @Test
    void questByTitleSingleMatchGivesDetail() {
        Map<String, Object> out = call(FtbQuestsTools.QUEST, Map.of("quest", "GOLD"));
        assertEquals(Q1, out.get("id"));
        assertTrue(out.containsKey("tasks"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void questByTitleSeveralMatchesListsThem() {
        reader.manyMatches = 25;
        Map<String, Object> out = call(FtbQuestsTools.QUEST, Map.of("quest", "quest"));
        assertEquals(true, out.get("ambiguous"));
        assertEquals(true, out.get("truncated"));
        assertTrue(out.containsKey("truncated_reason"));
        List<Map<String, Object>> matches = (List<Map<String, Object>>) out.get("matches");
        assertEquals(FtbQuestsTools.MAX_MATCHES, matches.size());
        assertEquals("Quest 0", matches.get(0).get("title"));
        assertEquals("Chap", matches.get(0).get("chapter"));
        assertEquals(true, out.get("untrusted"));
    }

    @Test
    void questErrors() {
        assertThrows(ToolArgException.class, () -> call(FtbQuestsTools.QUEST, Map.of()));
        assertThrows(ToolArgException.class, () -> call(FtbQuestsTools.QUEST, Map.of("quest", "  ")));
        assertThrows(ToolNotAvailableException.class, () -> call(FtbQuestsTools.QUEST, Map.of("quest", "zzzz")));
    }
}
