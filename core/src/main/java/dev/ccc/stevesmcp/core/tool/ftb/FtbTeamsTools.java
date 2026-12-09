package dev.ccc.stevesmcp.core.tool.ftb;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.ftb.FtbTeamsReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** {@code ftb_list_teams} and {@code ftb_team} (FTB Teams). */
public final class FtbTeamsTools implements ToolGroup {

    public static final ToolDescriptor LIST_TEAMS = new ToolDescriptor("ftb_list_teams",
            "FTB teams (player, party and server teams): id, name, type, owner and member count. Optional "
                    + "case-insensitive search on name, short name or id. Names are player-chosen and marked untrusted.",
            ToolDescriptor.schema(Schemas.merge(
                    Schemas.props("search", Schemas.string(64, "Text in the team name, short name or id.")),
                    Schemas.paging()), List.of()), Capability.FTB_TEAMS);

    public static final ToolDescriptor TEAM = new ToolDescriptor("ftb_team",
            "One FTB team with its owner, members and ranks. Give `team` (team id, short name like Name#1a2b3c4d, "
                    + "or exact display name) or `player` (name or uuid; their party if they are in one).",
            ToolDescriptor.schema(Schemas.merge(
                    FtbTeamArgs.teamProperty("Team id, short name or exact display name."),
                    FtbTeamArgs.playerProperty()), List.of()), Capability.FTB_TEAMS);

    private final FtbTeamsReader reader;

    public FtbTeamsTools(FtbTeamsReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.FTB_TEAMS;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(LIST_TEAMS, TEAM);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "ftb_list_teams" -> listTeams(args);
            case "ftb_team" -> team(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> listTeams(ToolArgs args) {
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        var paging = args.paging();
        List<FtbTeamsReader.TeamSummary> matches = new ArrayList<>();
        for (FtbTeamsReader.TeamSummary summary : reader.listTeams()) {
            if (search.isEmpty() || matches(summary.team(), search)) {
                matches.add(summary);
            }
        }
        Page<FtbTeamsReader.TeamSummary> page = Page.of(matches, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (FtbTeamsReader.TeamSummary summary : page.items()) {
            items.add(summary(summary));
        }
        return Answers.page(items, page, true);
    }

    private static boolean matches(TeamRef ref, String search) {
        return ref.name().toLowerCase(Locale.ROOT).contains(search)
                || ref.shortName().toLowerCase(Locale.ROOT).contains(search)
                || ref.id().toLowerCase(Locale.ROOT).contains(search);
    }

    private Map<String, Object> team(ToolArgs args) {
        TeamRef ref = FtbTeamArgs.resolve(reader, args, true);
        FtbTeamsReader.TeamDetail detail = reader.team(ref.id())
                .orElseThrow(() -> new ToolNotAvailableException("team no longer exists: " + ref.id()));
        Map<String, Object> out = summary(detail.summary());
        out.put("description", UntrustedText.clean(detail.description(), 300));
        out.put("color", detail.color());
        out.put("free_to_join", detail.freeToJoin());
        List<Map<String, Object>> members = new ArrayList<>();
        for (FtbTeamsReader.TeamMember member : detail.members()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", member.id());
            m.put("name", UntrustedText.clean(member.name(), 64));
            m.put("rank", member.rank());
            m.put("online", member.online());
            members.add(m);
        }
        out.put("members", members);
        out.put("untrusted", true);
        return out;
    }

    private static Map<String, Object> summary(FtbTeamsReader.TeamSummary summary) {
        Map<String, Object> out = new LinkedHashMap<>(FtbTeamArgs.team(summary.team()));
        Map<String, Object> owner = null;
        if (summary.ownerId() != null) {
            owner = new LinkedHashMap<>();
            owner.put("id", summary.ownerId());
            owner.put("name", summary.ownerName() == null ? null : UntrustedText.clean(summary.ownerName(), 64));
        }
        out.put("owner", owner);
        out.put("member_count", summary.memberCount());
        return out;
    }
}
