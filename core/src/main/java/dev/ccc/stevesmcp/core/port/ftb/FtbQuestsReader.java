package dev.ccc.stevesmcp.core.port.ftb;

import dev.ccc.stevesmcp.core.port.Page;

import java.util.List;
import java.util.Optional;

/**
 * Read access to FTB Quests. All titles are RAW (they may hold {@code &} colour codes); the tools clean them.
 * Methods throw ToolNotAvailableException("quests not loaded yet") before the quest file is loaded.
 */
public interface FtbQuestsReader extends FtbTeamResolver {

    /**
     * Progress of one team.
     *
     * @param teamId         team uuid; a team without progress data counts as 0%
     * @param chapterQuery   null, a 16-digit hex chapter id, or text in the chapter title (ignoring case)
     * @param maxOpenPerChapter cap of the open quests listed per chapter (0 for totals only)
     * @param onlyAvailable whether to exclude dependency-locked quests from the open list and its count
     * @throws dev.ccc.stevesmcp.core.tool.ToolNotAvailableException when the chapter query matches nothing
     */
    ProgressReport progress(String teamId, String chapterQuery, int offset, int limit, int maxOpenPerChapter,
                            boolean onlyAvailable);

    /** Quests whose id equals the hex id; empty when there is none. */
    Optional<QuestDetail> questById(String hexId);

    /** Quests whose title contains the text (ignoring case and colour codes), at most {@code max} of them. */
    QuestSearch searchQuests(String text, int max);

    record Ref(String id, String title) {
    }

    /**
     * @param available the quest's FTB dependency requirement is met
     */
    record OpenQuest(String id, String title, boolean available, boolean started) {
    }

    /**
     * @param optionalTotal quests flagged optional, included in total and eligible to be counted as completed
     * @param openQuests the first open quests of the chapter, capped; {@code openTotal} is the filtered count
     */
    record ChapterProgress(String id, String title, int completed, int total, int optionalTotal, int openTotal,
                           List<OpenQuest> openQuests) {

        public ChapterProgress {
            openQuests = List.copyOf(openQuests);
        }
    }

    /**
     * @param hasProgress false when the team has no progress data at all
     * @param chapters    one page of chapters; its total counts the chapters that matched
     */
    record ProgressReport(boolean hasProgress, int completedQuests, int totalQuests,
                          Page<ChapterProgress> chapters) {
    }

    record QuestHit(String id, String title, String chapterTitle) {
    }

    /** @param more true when more than the returned hits matched */
    record QuestSearch(List<QuestHit> hits, boolean more) {

        public QuestSearch {
            hits = List.copyOf(hits);
        }
    }

    record TaskView(String id, String type, String title, long maxProgress) {
    }

    record RewardView(String type, String title, boolean teamReward) {
    }

    /** @param teamName null when the team no longer exists */
    record CompletedBy(String teamId, String teamName, long completedAtMillis) {
    }

    /**
     * @param completedByTotal how many teams completed it; {@code completedBy} holds the first few
     */
    record QuestDetail(String id, String title, Ref chapter, boolean optional, boolean repeatable,
                       List<TaskView> tasks, List<RewardView> rewards, List<Ref> dependencies,
                       int completedByTotal, List<CompletedBy> completedBy) {

        public QuestDetail {
            tasks = List.copyOf(tasks);
            rewards = List.copyOf(rewards);
            dependencies = List.copyOf(dependencies);
            completedBy = List.copyOf(completedBy);
        }
    }
}
