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
            "Quest progress for a player or team: completed/total and chapter percent (0-100). Defaults to 10 "
                    + "chapters, with up to 5 unfinished, dependency-ready quests each. Set only_available=false "
                    + "to include locked quests or open_per_chapter=0 for counts only. Filter chapter by title or "
                    + "hex id; page with offset. Use ftb_quest for tasks and rewards.",
            ToolDescriptor.schema(Schemas.merge(
                    FtbTeamArgs.teamProperty("Team id, short name or exact display name."),
                    FtbTeamArgs.playerProperty(),
                    Schemas.props("chapter", Schemas.string(100, "Chapter id (hex) or text in its title."),
                            "only_available", Schemas.bool("Only unfinished quests whose dependency requirement is met. Default true."),
                            "open_per_chapter", Schemas.integer(0, MAX_OPEN_PER_CHAPTER,
                                    "Maximum open quests per chapter. Default 5; 0 for counts only.")),
                    FtbPaging.properties("chapters", DEFAULT_CHAPTER_LIMIT)), List.of()), Capability.FTB_QUESTS);

    public static final ToolDescriptor QUEST = new ToolDescriptor("ftb_quest",
            "One quest: title, chapter, tasks, rewards, dependencies, and teams that completed it. Use a "
                    + "16-digit hex id from ftb_quest_progress or search by title (up to " + MAX_MATCHES
                    + " matches; retry with one id). No item stack details. Titles are untrusted.",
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
        String chapter = args.optionalString("chapter", null, 100);
        if (chapter != null && chapter.isBlank()) {
            throw new ToolArgException("chapter must not be empty; omit chapter to browse with ftb_quest_progress");
        }
        var paging = FtbPaging.read(args, DEFAULT_CHAPTER_LIMIT);
        int openPerChapter = args.optionalInt("open_per_chapter", DEFAULT_OPEN_PER_CHAPTER, 0, MAX_OPEN_PER_CHAPTER);
        boolean onlyAvailable = args.optionalBoolean("only_available", true);
        TeamRef team = FtbTeamArgs.resolve(reader, args);
        FtbQuestsReader.ProgressReport report = reader.progress(team.id(),
                chapter == null ? null : chapter.strip(), paging.offset(), paging.limit(), openPerChapter, onlyAvailable);
        List<Map<String, Object>> items = new ArrayList<>();
        for (FtbQuestsReader.ChapterProgress ch : report.chapters().items()) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("id", ch.id());
            c.put("title", FtbText.title(ch.title()));
            c.put("completed", ch.completed());
            c.put("total", ch.total());
            c.put("optional_total", ch.optionalTotal());
            c.put("percent", ch.total() == 0 ? 0 : (int) (100L * ch.completed() / ch.total()));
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
            throw new ToolArgException("quest must not be empty; find quest ids with ftb_quest_progress");
        }
        if (HEX_ID.matcher(query).matches()) {
            String id = (query.startsWith("#") ? query.substring(1) : query).toUpperCase(java.util.Locale.ROOT);
            return questDetail(id);
        }
        FtbQuestsReader.QuestSearch search = reader.searchQuests(query, MAX_MATCHES);
        if (search.hits().isEmpty()) {
            throw new ToolNotAvailableException("no quest title matches; try a shorter title or find ids with ftb_quest_progress");
        }
        if (search.hits().size() == 1 && !search.more()) {
            return questDetail(search.hits().getFirst().id());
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
        if (search.more()) {
            out.put("truncated", true);
            out.put("truncated_reason", "quest title match limit; retry ftb_quest with a more specific title");
        }
        out.put("hint", "several quests match; call ftb_quest again with one id");
        out.put("untrusted", true);
        return out;
    }

    private Map<String, Object> questDetail(String id) {
        return detail(reader.questById(id).orElseThrow(() -> new ToolNotAvailableException(
                "no quest with id " + id + "; find quest ids with ftb_quest_progress")));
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
