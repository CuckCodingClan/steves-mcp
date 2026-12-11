package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.ftb.FtbTeamsReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import dev.ftb.mods.ftbteams.api.TeamRank;
import dev.ftb.mods.ftbteams.api.property.TeamProperties;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** {@link FtbTeamsReader} over the FTB Teams API. Copies everything into records on the calling (server) thread. */
final class FtbTeamsData implements FtbTeamsReader {

    @Override
    public List<TeamSummary> listTeams() {
        TeamManager tm = FtbTeamLookup.manager();
        List<TeamSummary> out = new ArrayList<>();
        for (Team team : tm.getTeams()) {
            try {
                out.add(summary(tm, team));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        out.sort(Comparator.comparing((TeamSummary s) -> s.team().type())
                .thenComparing(s -> s.team().name().toLowerCase(java.util.Locale.ROOT))
                .thenComparing(s -> s.team().id()));
        return out;
    }

    @Override
    public Optional<TeamDetail> team(String id) {
        TeamManager tm = FtbTeamLookup.manager();
        UUID uuid = FtbTeamLookup.parseUuid(id);
        if (uuid == null) {
            return Optional.empty();
        }
        return tm.getTeamByID(uuid).map(team -> detail(tm, team));
    }

    @Override
    public List<TeamRef> findTeams(String query) {
        return FtbTeamLookup.findTeams(query);
    }

    @Override
    public List<TeamRef> findTeamsOfPlayer(String player) {
        return FtbTeamLookup.findTeamsOfPlayer(player);
    }

    private static TeamSummary summary(TeamManager tm, Team team) {
        UUID owner = FtbTeamLookup.owner(team);
        return new TeamSummary(FtbTeamLookup.ref(team), owner == null ? null : owner.toString(),
                owner == null ? null : FtbTeamLookup.playerName(tm, owner), team.getMembers().size());
    }

    private static TeamDetail detail(TeamManager tm, Team team) {
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : team.getOnlineMembers()) {
            online.add(player.getUUID());
        }
        List<TeamMember> members = new ArrayList<>();
        for (Map.Entry<UUID, TeamRank> e : team.getPlayersByRank(TeamRank.MEMBER).entrySet()) {
            try {
                members.add(new TeamMember(e.getKey().toString(), FtbTeamLookup.playerName(tm, e.getKey()),
                        e.getValue().getSerializedName(), online.contains(e.getKey())));
            } catch (RuntimeException | LinkageError err) {
                Skipped.one(err);
            }
        }
        List<TeamRank> order = List.of(TeamRank.OWNER, TeamRank.OFFICER, TeamRank.MEMBER);
        members.sort(Comparator.comparingInt((TeamMember m) -> rankIndex(order, m.rank()))
                .thenComparing(m -> m.name().toLowerCase(java.util.Locale.ROOT))
                .thenComparing(TeamMember::id));
        String description = team.getProperty(TeamProperties.DESCRIPTION);
        int rgb = team.getProperty(TeamProperties.COLOR).rgb() & 0xFFFFFF;
        return new TeamDetail(summary(tm, team), description == null ? "" : description,
                String.format("#%06X", rgb), team.getProperty(TeamProperties.FREE_TO_JOIN), members);
    }

    private static int rankIndex(List<TeamRank> order, String serialized) {
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).getSerializedName().equals(serialized)) {
                return i;
            }
        }
        return order.size();
    }
}
