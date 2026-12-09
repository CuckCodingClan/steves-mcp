package dev.ccc.stevesmcp.core.tool.ftb;

import dev.ccc.stevesmcp.core.port.ftb.FtbTeamResolver;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The {@code team} / {@code player} arguments shared by the FTB tools. */
final class FtbTeamArgs {

    static final int MAX_CANDIDATES = 10;

    private FtbTeamArgs() {
    }

    static Map<String, Object> teamProperty(String description) {
        return Schemas.props("team", Schemas.string(100, description));
    }

    static Map<String, Object> playerProperty() {
        return Schemas.props("player",
                Schemas.string(64, "Player name or uuid; selects the player's team (the party if in one)."));
    }

    /** Exactly one of {@code team} or {@code player} must be given. */
    static TeamRef resolve(FtbTeamResolver resolver, ToolArgs args) {
        String team = args.optionalString("team", null, 100);
        String player = args.optionalString("player", null, 64);
        if ((team == null) == (player == null)) {
            throw new ToolArgException("give exactly one of team or player; use ftb_list_teams to find a team id");
        }
        String query = (team != null ? team : player).strip();
        if (query.isEmpty()) {
            throw new ToolArgException((team != null ? "team" : "player")
                    + " must not be empty; browse team ids with ftb_list_teams");
        }
        List<TeamRef> found = team != null ? resolver.findTeams(query) : resolver.findTeamsOfPlayer(query);
        if (found.isEmpty()) {
            throw new ToolNotAvailableException(team != null
                    ? "no team matches; use ftb_list_teams to find a team id"
                    : "no known player matches; use list_players for online names or ftb_list_teams for team ids");
        }
        if (found.size() > 1) {
            found = found.stream().sorted(Comparator.comparing(TeamRef::id)).toList();
            StringBuilder sb = new StringBuilder("several teams match; retry with a team id (browse with ftb_list_teams): ");
            for (int i = 0; i < Math.min(found.size(), MAX_CANDIDATES); i++) {
                TeamRef ref = found.get(i);
                sb.append(i == 0 ? "" : ", ").append(ref.id()).append(" (").append(ref.type()).append(')');
            }
            if (found.size() > MAX_CANDIDATES) {
                sb.append(", ... ").append(found.size() - MAX_CANDIDATES).append(" more");
            }
            throw new ToolNotAvailableException(sb.toString());
        }
        return found.get(0);
    }

    /** {@code {id, name, short_name, type}}; the name is player-chosen and cleaned. */
    static Map<String, Object> team(TeamRef ref) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", ref.id());
        out.put("name", UntrustedText.clean(ref.name(), FtbText.MAX_NAME));
        out.put("short_name", UntrustedText.clean(ref.shortName(), FtbText.MAX_NAME));
        out.put("type", ref.type());
        return out;
    }
}
