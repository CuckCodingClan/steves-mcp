package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.ftb.FtbQuestsReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.core.tool.ftb.FtbText;
import dev.ccc.stevesmcp.mod.Ids;
import dev.ftb.mods.ftbquests.quest.BaseQuestFile;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.ChapterGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.task.Task;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link FtbQuestsReader} over FTB Quests. Read-only: team progress comes from {@code getNullableTeamData} (a team
 * without data counts as 0%), never from the get-or-create variants. Quest objects are not kept between calls.
 * Titles are handed on raw (they may hold {@code &} codes); the tools clean them.
 */
final class FtbQuestsData implements FtbQuestsReader {

    private static final int MAX_COMPLETED_BY = 20;

    private static ServerQuestFile file() {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        // The file object exists from ServerAboutToStart but is empty until ServerStarted has loaded it.
        if (file == null || file.getAllChapters().isEmpty()) {
            throw new ToolNotAvailableException("no quest chapters loaded; check ftbquests in server_info and retry after startup");
        }
        return file;
    }

    private static String code(long id) {
        return QuestObjectBase.getCodeString(id);
    }

    /** Raw title, or the object's own fallback title (first task, item name, ...) when none is set. */
    private static String rawTitle(QuestObjectBase object) {
        String raw = object.getRawTitle();
        return raw == null || raw.isBlank() ? object.getTitle().getString() : raw;
    }

    private static boolean isOpen(TeamData td, Quest quest) {
        return td == null || !td.isCompleted(quest);
    }

    private static boolean available(TeamData td, Quest quest) {
        return td == null ? !quest.hasDependencies() : td.areDependenciesComplete(quest);
    }

    @Override
    public ProgressReport progress(String teamId, String chapterQuery, int offset, int limit, int maxOpenPerChapter,
                                   boolean onlyAvailable) {
        ServerQuestFile file = file();
        UUID id = FtbTeamLookup.parseUuid(teamId);
        TeamData td = id == null ? null : file.getNullableTeamData(id);

        List<Chapter> chapters = new ArrayList<>();
        for (ChapterGroup group : file.getChapterGroups()) {
            for (Chapter chapter : group.getChapters()) {
                if (!chapter.isAlwaysInvisible() && matchesChapter(chapter, chapterQuery)) {
                    chapters.add(chapter);
                }
            }
        }
        if (chapterQuery != null && chapters.isEmpty()) {
            throw new ToolNotAvailableException("no chapter matches; call ftb_quest_progress without chapter to browse");
        }
        chapters.sort(Comparator.comparing(chapter -> code(chapter.getId())));
        int completedAll = 0;
        int totalAll = 0;
        for (Chapter chapter : chapters) {
            for (Quest quest : chapter.getQuests()) {
                totalAll++;
                if (td != null && td.isCompleted(quest)) {
                    completedAll++;
                }
            }
        }
        Page<Chapter> page = Page.of(chapters, offset, limit);
        List<ChapterProgress> out = new ArrayList<>();
        for (Chapter chapter : page.items()) {
            try {
                out.add(chapterProgress(chapter, td, maxOpenPerChapter, onlyAvailable));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new ProgressReport(td != null, completedAll, totalAll,
                new Page<>(out, page.total(), page.offset(), page.hasMore()));
    }

    private static ChapterProgress chapterProgress(Chapter chapter, TeamData td, int maxOpenPerChapter,
                                                    boolean onlyAvailable) {
        int completed = 0;
        int optional = 0;
        int open = 0;
        List<Quest> ready = new ArrayList<>();
        List<Quest> locked = new ArrayList<>();
        var quests = chapter.getQuests();
        for (Quest quest : quests) {
            if (quest.isOptional()) {
                optional++;
            }
            if (!isOpen(td, quest)) {
                completed++;
                continue;
            }
            boolean available = available(td, quest);
            if (available || !onlyAvailable) {
                open++;
                List<Quest> candidates = available ? ready : locked;
                if (candidates.size() < maxOpenPerChapter) {
                    candidates.add(quest);
                }
            }
        }
        List<OpenQuest> openList = new ArrayList<>();
        appendOpen(ready, true, td, maxOpenPerChapter, openList);
        appendOpen(locked, false, td, maxOpenPerChapter, openList);
        return new ChapterProgress(code(chapter.getId()), rawTitle(chapter), completed,
                quests.size(), optional, open, openList);
    }

    private static void appendOpen(List<Quest> quests, boolean available, TeamData td, int limit, List<OpenQuest> out) {
        for (Quest quest : quests) {
            if (out.size() == limit) {
                break;
            }
            try {
                out.add(new OpenQuest(code(quest.getId()), rawTitle(quest), available, td != null && td.isStarted(quest)));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
    }

    private static boolean matchesChapter(Chapter chapter, String query) {
        if (query == null) {
            return true;
        }
        String hex = query.startsWith("#") ? query.substring(1) : query;
        if (code(chapter.getId()).equalsIgnoreCase(hex)) {
            return true;
        }
        return FtbText.plain(rawTitle(chapter)).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    @Override
    public Optional<QuestDetail> questById(String hexId) {
        ServerQuestFile file = file();
        long id = QuestObjectBase.parseCodeString(hexId);
        Quest quest = id == 0L ? null : file.getQuest(id);
        return quest == null ? Optional.empty() : Optional.of(detail(file, quest));
    }

    @Override
    public QuestSearch searchQuests(String text, int max) {
        ServerQuestFile file = file();
        String needle = FtbText.plain(text).toLowerCase(Locale.ROOT);
        List<QuestHit> hits = new ArrayList<>();
        boolean more = false;
        search:
        for (ChapterGroup group : file.getChapterGroups()) {
            for (Chapter chapter : group.getChapters()) {
                for (Quest quest : chapter.getQuests()) {
                    try {
                        String title = rawTitle(quest);
                        if (FtbText.plain(title).toLowerCase(Locale.ROOT).contains(needle)) {
                            if (hits.size() == max) {
                                more = true;
                                break search;
                            }
                            hits.add(new QuestHit(code(quest.getId()), title, rawTitle(chapter)));
                        }
                    } catch (RuntimeException | LinkageError e) {
                        Skipped.one(e);
                    }
                }
            }
        }
        return new QuestSearch(hits, more);
    }

    private static QuestDetail detail(BaseQuestFile file, Quest quest) {
        List<TaskView> tasks = new ArrayList<>();
        for (Task task : quest.getTasks()) {
            try {
                tasks.add(new TaskView(code(task.getId()), Ids.text(task.getType().getTypeId()),
                        task.getTitle().getString(), task.getMaxProgress()));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        List<RewardView> rewards = new ArrayList<>();
        for (Reward reward : quest.getRewards()) {
            try {
                rewards.add(new RewardView(Ids.text(reward.getType().getTypeId()), reward.getTitle().getString(),
                        reward.isTeamReward()));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        List<Ref> deps = new ArrayList<>();
        quest.streamDependencies().sorted(Comparator.comparingLong(QuestObjectBase::getId)).forEach(dep -> {
            try {
                deps.add(new Ref(code(dep.getId()), rawTitle(dep)));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        });

        List<CompletedBy> done = new ArrayList<>();
        int doneTotal = 0;
        for (TeamData td : file.getAllTeamData()) {
            if (td.isCompleted(quest)) {
                doneTotal++;
                long when = td.getCompletedTime(quest.getId()).map(Date::getTime).orElse(0L);
                done.add(new CompletedBy(td.getTeamId().toString(), teamName(td.getTeamId()), when));
            }
        }
        done.sort(Comparator.comparingLong(CompletedBy::completedAtMillis).thenComparing(CompletedBy::teamId));
        List<CompletedBy> shown = done.size() > MAX_COMPLETED_BY ? done.subList(0, MAX_COMPLETED_BY) : done;

        Chapter chapter = quest.getChapter();
        return new QuestDetail(code(quest.getId()), rawTitle(quest),
                new Ref(code(chapter.getId()), rawTitle(chapter)), quest.isOptional(), quest.canBeRepeated(),
                tasks, rewards, deps, doneTotal, shown);
    }

    private static String teamName(UUID id) {
        try {
            return FtbTeamLookup.manager().getTeamByID(id).map(FtbTeamLookup::displayName).orElse(null);
        } catch (ToolNotAvailableException e) {
            return null;
        }
    }

    @Override
    public List<TeamRef> findTeams(String query) {
        return FtbTeamLookup.findTeams(query);
    }

    @Override
    public List<TeamRef> findTeamsOfPlayer(String player) {
        return FtbTeamLookup.findTeamsOfPlayer(player);
    }
}
