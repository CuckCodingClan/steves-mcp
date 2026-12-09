package dev.ccc.stevesmcp.core.port.ftb;

import java.util.List;

/** Finds FTB teams for the tools that take a {@code team} or {@code player} argument. Never creates anything. */
public interface FtbTeamResolver {

    /**
     * Teams matching {@code query}: a team uuid, else a short name ({@code Name#1a2b3c4d}), else every team whose
     * display name equals the query ignoring case. Empty when none match.
     */
    List<TeamRef> findTeams(String query);

    /**
     * The effective team (the party if the player is in one, else the player's own team) of a known player given
     * by uuid or by name (ignoring case). Empty when the player is unknown.
     */
    List<TeamRef> findTeamsOfPlayer(String player);
}
