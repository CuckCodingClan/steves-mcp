package dev.ccc.stevesmcp.core.tool.ftb;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.ftb.FtbQuestsReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** {@code ftb_quest_progress} and {@code ftb_quest} (FTB Quests). */
public final class FtbQuestsTools implements ToolGroup {

    /** Most quests a title search returns. */
    public static final int MAX_MATCHES = 20;
    /** Most open quests listed per chapter. */
    public static final int MAX_OPEN_PER_CHAPTER = 20;

    private static final int DEFAULT_CHAPTER_LIMIT = 10;
    private static final int DEFAULT_OPEN_PER_CHAPTER = 5;
    private static final Pattern HEX_ID = Pattern.compile("#?[0-9A-Fa-f]{16}");

    public static final ToolDescriptor QUEST_PROGRESS = new ToolDescriptor("ftb_quest_progress",
            "Quest progress of a team: per chapter completed/total quests, percent, and the first open quests "
                    + "(with whether their dependencies are done). Give `team` (id, short name or exact display name) or "
                    + "`player`. Optional `chapter` (16-digit hex id or text in the title) narrows it. Titles are "
                    + "marked untrusted.",
            ToolDescriptor.schema(Schemas.merge(
                    FtbTeamArgs.teamProperty("Team id, short name or exact display name."),
                    FtbTeamArgs.playerProperty(),
                    Schemas.props("chapter", Schemas.string(100, "Chapter id (hex) or text in its title.")),
                    Schemas.paging()), List.of()), Capability.FTB_QUESTS);

    public static final ToolDescriptor QUEST = new ToolDescriptor("ftb_quest",
            "One quest: title, chapter, tasks, rewards, dependencies, and the teams that completed it. `quest` is "
                    + "a 16-digit hex id or a case-insensitive title search; more than one match returns the list "
                    + "(max " + MAX_MATCHES + ") instead. Titles are marked untrusted.",
            ToolDescriptor.schema(Schemas.props("quest", Schemas.string(100, "Quest id (hex) or text in its title.")),
                    List.of("quest")), Capability.FTB_QUESTS);

    private final FtbQuestsReader reader;

    public FtbQuestsTools(FtbQuestsReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.FTB_QUESTS;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(QUEST_PROGRESS, QUEST);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "ftb_quest_progress" -> progress(args);
            case "ftb_quest" -> quest(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> progress(ToolArgs args) {
        TeamRef team = FtbTeamArgs.resolve(reader, args, true);
        String chapter = args.optionalString("chapter", null, 100);
        if (chapter != null && chapter.isBlank()) {
            throw new ToolArgException("chapter must not be empty");
        }
        var paging = args.paging();
        FtbQuestsReader.ProgressReport report = reader.progress(team.id(),
                chapter == null ? null : chapter.strip(), paging.offset(), paging.limit(), MAX_OPEN_PER_CHAPTER);
        List<Map<String, Object>> items = new ArrayList<>();
        for (FtbQuestsReader.ChapterProgress ch : report.chapters().items()) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("id", ch.id());
            c.put("title", FtbText.title(ch.title()));
            c.put("completed", ch.completed());
            c.put("total", ch.total());
            c.put("percent", ch.percent());
            c.put("open_total", ch.openTotal());
            List<Map<String, Object>> open = new ArrayList<>();
            for (FtbQuestsReader.OpenQuest q : ch.openQuests()) {
                Map<String, Object> o = new LinkedHashMap<>();
                o.put("id", q.id());
                o.put("title", FtbText.title(q.title()));
                o.put("available", q.available());
                o.put("started", q.started());
                open.add(o);
            }
            c.put("open_quests", open);
            c.put("open_truncated", ch.openTotal() > ch.openQuests().size());
            items.add(c);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("team", FtbTeamArgs.team(team));
        out.put("has_progress", report.hasProgress());
        out.put("completed_quests", report.completedQuests());
        out.put("total_quests", report.totalQuests());
        out.putAll(Answers.page(items, report.chapters(), true));
        return out;
    }

    private Map<String, Object> quest(ToolArgs args) {
        String query = args.requiredString("quest", 100).strip();
        if (query.isEmpty()) {
            throw new ToolArgException("quest must not be empty");
        }
        if (HEX_ID.matcher(query).matches()) {
            String id = (query.startsWith("#") ? query.substring(1) : query).toUpperCase(java.util.Locale.ROOT);
            return detail(reader.questById(id)
                    .orElseThrow(() -> new ToolNotAvailableException("no quest with id " + id)));
        }
        FtbQuestsReader.QuestSearch search = reader.searchQuests(query, MAX_MATCHES);
        if (search.hits().isEmpty()) {
            throw new ToolNotAvailableException("no quest title contains '" + UntrustedText.clean(query, 60) + "'");
        }
        if (search.hits().size() == 1 && !search.more()) {
            String id = search.hits().get(0).id();
            return detail(reader.questById(id)
                    .orElseThrow(() -> new ToolNotAvailableException("quest no longer exists: " + id)));
        }
        List<Map<String, Object>> matches = new ArrayList<>();
        for (FtbQuestsReader.QuestHit hit : search.hits()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", hit.id());
            m.put("title", FtbText.title(hit.title()));
            m.put("chapter", FtbText.title(hit.chapterTitle()));
            matches.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ambiguous", true);
        out.put("matches", matches);
        out.put("more", search.more());
        out.put("hint", "several quests match; call again with one id");
        out.put("untrusted", true);
        return out;
    }

    private static Map<String, Object> detail(FtbQuestsReader.QuestDetail d) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", d.id());
        out.put("title", FtbText.title(d.title()));
        out.put("chapter", ref(d.chapter()));
        out.put("optional", d.optional());
        out.put("repeatable", d.repeatable());
        List<Map<String, Object>> tasks = new ArrayList<>();
        for (FtbQuestsReader.TaskView t : d.tasks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.id());
            m.put("type", t.type());
            m.put("title", FtbText.title(t.title()));
            m.put("max_progress", t.maxProgress());
            tasks.add(m);
        }
        out.put("tasks", tasks);
        List<Map<String, Object>> rewards = new ArrayList<>();
        for (FtbQuestsReader.RewardView r : d.rewards()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", r.type());
            m.put("title", FtbText.title(r.title()));
            m.put("team_reward", r.teamReward());
            rewards.add(m);
        }
        out.put("rewards", rewards);
        List<Map<String, Object>> deps = new ArrayList<>();
        for (FtbQuestsReader.Ref r : d.dependencies()) {
            deps.add(ref(r));
        }
        out.put("dependencies", deps);
        out.put("completed_by_total", d.completedByTotal());
        List<Map<String, Object>> by = new ArrayList<>();
        for (FtbQuestsReader.CompletedBy c : d.completedBy()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("team_id", c.teamId());
            m.put("team_name", c.teamName() == null ? null : UntrustedText.clean(c.teamName(), FtbText.MAX_NAME));
            m.put("completed_at_ms", c.completedAtMillis());
            by.add(m);
        }
        out.put("completed_by", by);
        out.put("completed_by_truncated", d.completedByTotal() > by.size());
        out.put("untrusted", true);
        return out;
    }

    private static Map<String, Object> ref(FtbQuestsReader.Ref r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id());
        m.put("title", FtbText.title(r.title()));
        return m;
    }
}
