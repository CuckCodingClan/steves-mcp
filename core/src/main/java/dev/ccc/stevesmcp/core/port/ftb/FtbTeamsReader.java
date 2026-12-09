package dev.ccc.stevesmcp.core.port.ftb;

import java.util.List;
import java.util.Optional;

/** Read access to FTB Teams. Methods throw ToolNotAvailableException when the team manager is not up. */
public interface FtbTeamsReader extends FtbTeamResolver {

    /** Every team (player, party and server teams) in a stable snapshot. */
    List<TeamSummary> listTeams();

    /** One team in detail, by uuid. */
    Optional<TeamDetail> team(String id);

    /**
     * @param ownerId   uuid of the owner; null for a server team
     * @param ownerName the owner's player name, null when unknown
     */
    record TeamSummary(TeamRef team, String ownerId, String ownerName, int memberCount) {
    }

    /** @param rank {@code member}, {@code officer} or {@code owner} */
    record TeamMember(String id, String name, String rank, boolean online) {
    }

    /**
     * @param color hex {@code #RRGGBB}
     */
    record TeamDetail(TeamSummary summary, String description, String color, boolean freeToJoin,
                      List<TeamMember> members) {

        public TeamDetail {
            members = List.copyOf(members);
        }
    }
}
