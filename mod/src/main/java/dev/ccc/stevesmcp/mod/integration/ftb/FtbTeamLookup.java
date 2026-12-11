package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import dev.ftb.mods.ftbteams.api.property.TeamProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;

/**
 * Read-only lookups on FTB Teams, shared by the three FTB readers. FTB Chunks and FTB Quests both require FTB
 * Teams, so using it from their readers is safe. Only reached from the readers' {@code create()} path.
 */
final class FtbTeamLookup {

    private FtbTeamLookup() {
    }

    static TeamManager manager() {
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded()) {
            throw new ToolNotAvailableException("FTB Teams is not ready; check integrations in server_info and retry after startup");
        }
        return api.getManager();
    }

    static String type(Team team) {
        return team.isPlayerTeam() ? "player" : team.isPartyTeam() ? "party" : "server";
    }

    static String displayName(Team team) {
        String name = team.getProperty(TeamProperties.DISPLAY_NAME);
        return name == null ? "" : name;
    }

    static TeamRef ref(Team team) {
        return new TeamRef(team.getId().toString(), displayName(team), team.getShortName(), type(team));
    }

    static UUID parseUuid(String text) {
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** A team id, else a short name, else display name equal ignoring case. Never creates a team. */
    static List<TeamRef> findTeams(String query) {
        TeamManager tm = manager();
        UUID id = parseUuid(query);
        if (id != null) {
            return tm.getTeamByID(id).map(t -> List.of(ref(t))).orElse(List.of());
        }
        List<TeamRef> byName = new ArrayList<>();
        for (Team team : tm.getTeams()) {
            if (team.getShortName().equals(query)) {
                return List.of(ref(team));
            }
            if (displayName(team).equalsIgnoreCase(query)) {
                byName.add(ref(team));
            }
        }
        return byName;
    }

    /** The effective team of a known player (uuid or personal-team name). */
    static List<TeamRef> findTeamsOfPlayer(String player) {
        TeamManager tm = manager();
        UUID id = parseUuid(player);
        if (id == null) {
            for (Map.Entry<UUID, ? extends Team> entry : tm.getKnownPlayerTeams().entrySet()) {
                if (displayName(entry.getValue()).equalsIgnoreCase(player)) {
                    id = entry.getKey();
                    break;
                }
            }
        }
        if (id == null) {
            return List.of();
        }
        return tm.getTeamForPlayerID(id).map(t -> List.of(ref(t))).orElse(List.of());
    }

    /** The name of a player: the display name of the personal team, else the uuid. */
    static String playerName(TeamManager tm, UUID id) {
        return tm.getPlayerTeamForPlayerID(id).map(FtbTeamLookup::displayName).orElse(id.toString());
    }

    /** The owner's uuid per the research: getOwner(), else the player whose uuid is the team id, else an OWNER rank. */
    static UUID owner(Team team) {
        UUID owner = team.getOwner();
        if (owner != null && !Util.NIL_UUID.equals(owner)) {
            return owner;
        }
        if (team.isPlayerTeam()) {
            return team.getId();
        }
        for (Map.Entry<UUID, dev.ftb.mods.ftbteams.api.TeamRank> e
                : team.getPlayersByRank(dev.ftb.mods.ftbteams.api.TeamRank.OWNER).entrySet()) {
            if (e.getValue() == dev.ftb.mods.ftbteams.api.TeamRank.OWNER) {
                return e.getKey();
            }
        }
        return null;
    }
}
