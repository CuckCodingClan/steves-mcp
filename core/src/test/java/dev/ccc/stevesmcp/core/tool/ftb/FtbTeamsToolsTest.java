package dev.ccc.stevesmcp.core.tool.ftb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.ftb.FtbTeamsReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FtbTeamsToolsTest {

    static final TeamRef ALICE = new TeamRef("00000000-0000-0000-0000-00000000000a", "Alice", "Alice#0000000a", "player");
    static final TeamRef PARTY = new TeamRef("11111111-0000-0000-0000-000000000001", "The \u0007Crew", "The_Crew#11111111", "party");
    static final TeamRef SERVER = new TeamRef("22222222-0000-0000-0000-000000000002", "Spawn", "Spawn#22222222", "server");
    static final TeamRef TWIN1 = new TeamRef("33333333-0000-0000-0000-000000000003", "Twin", "Twin#33333333", "party");
    static final TeamRef TWIN2 = new TeamRef("44444444-0000-0000-0000-000000000004", "twin", "twin#44444444", "party");

    /** Resolution rules shared with the FTB Chunks and Quests tests. */
    static List<TeamRef> find(List<TeamRef> all, String query) {
        List<TeamRef> out = new ArrayList<>();
        for (TeamRef t : all) {
            if (t.id().equalsIgnoreCase(query) || t.shortName().equals(query)) {
                return List.of(t);
            }
            if (t.name().equalsIgnoreCase(query)) {
                out.add(t);
            }
        }
        return out;
    }

    static class FakeTeams implements FtbTeamsReader {
        final List<TeamRef> all = List.of(ALICE, PARTY, SERVER, TWIN1, TWIN2);

        @Override
        public List<TeamSummary> listTeams() {
            List<TeamSummary> out = new ArrayList<>();
            for (TeamRef t : all) {
                out.add(summary(t));
            }
            return out;
        }

        TeamSummary summary(TeamRef t) {
            return t == SERVER ? new TeamSummary(t, null, null, 0) : new TeamSummary(t, ALICE.id(), "Alice", 2);
        }

        @Override
        public Optional<TeamDetail> team(String id) {
            return all.stream().filter(t -> t.id().equals(id)).findFirst().map(t -> new TeamDetail(summary(t),
                    "desc\nline", "#FF8800", true, t == SERVER ? List.of() : List.of(
                            new TeamMember(ALICE.id(), "Alice", "owner", true),
                            new TeamMember("00000000-0000-0000-0000-00000000000b", "Bob", "member", false))));
        }

        @Override
        public List<TeamRef> findTeams(String query) {
            return find(all, query);
        }

        @Override
        public List<TeamRef> findTeamsOfPlayer(String player) {
            return player.toLowerCase(Locale.ROOT).equals("alice") ? List.of(PARTY) : List.of();
        }
    }

    private final FtbTeamsTools tools = new FtbTeamsTools(new FakeTeams());

    private Map<String, Object> call(ToolDescriptor tool, Map<String, Object> args) {
        return tools.call(tool.name(), ToolArgs.of(args, tool));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> answer) {
        return (List<Map<String, Object>>) answer.get("items");
    }

    @Test
    void listShapeAndUntrusted() {
        Map<String, Object> out = call(FtbTeamsTools.LIST_TEAMS, Map.of());
        assertEquals(5, out.get("total"));
        assertEquals(true, out.get("untrusted"));
        Map<String, Object> party = items(out).get(1);
        assertEquals("The  Crew", party.get("name"));
        assertEquals("party", party.get("type"));
        assertEquals(2, party.get("member_count"));
        assertEquals("Alice", ((Map<?, ?>) party.get("owner")).get("name"));
        assertNull(items(out).get(2).get("owner"));
    }

    @Test
    void listSearchAndPaging() {
        assertEquals(2, call(FtbTeamsTools.LIST_TEAMS, Map.of("search", "TWIN")).get("total"));
        assertEquals(1, call(FtbTeamsTools.LIST_TEAMS, Map.of("search", "22222222")).get("total"));
        Map<String, Object> page = call(FtbTeamsTools.LIST_TEAMS, Map.of("limit", 2, "offset", 1));
        assertEquals(2, items(page).size());
        assertEquals(true, page.get("has_more"));
        assertEquals(1, page.get("offset"));
    }

    @Test
    void teamByIdShortNameAndDisplayName() {
        assertEquals("Alice", call(FtbTeamsTools.TEAM, Map.of("team", ALICE.id())).get("name"));
        assertEquals("Spawn", call(FtbTeamsTools.TEAM, Map.of("team", "Spawn#22222222")).get("name"));
        Map<String, Object> out = call(FtbTeamsTools.TEAM, Map.of("team", "spawn"));
        assertEquals("server", out.get("type"));
        assertNull(out.get("owner"));
        assertEquals("desc line", out.get("description"));
        assertEquals("#FF8800", out.get("color"));
        assertEquals(true, out.get("untrusted"));
        assertEquals(0, ((List<?>) out.get("members")).size());
    }

    @Test
    void teamByPlayerUsesTheEffectiveTeam() {
        assertEquals(PARTY.id(), call(FtbTeamsTools.TEAM, Map.of("player", "ALICE")).get("id"));
        assertThrows(ToolNotAvailableException.class, () -> call(FtbTeamsTools.TEAM, Map.of("player", "bob")));
    }

    @Test
    void membersArePagedSeparatelyFromTeamSummary() {
        Map<String, Object> out = call(FtbTeamsTools.TEAM, Map.of("player", "Alice", "offset", 1, "limit", 1));
        assertEquals(PARTY.id(), out.get("id"));
        assertEquals(2, out.get("total"));
        assertEquals(1, out.get("offset"));
        assertEquals(false, out.get("has_more"));
        var members = (List<?>) out.get("members");
        assertEquals(1, members.size());
        assertEquals("member", ((Map<?, ?>) members.getFirst()).get("rank"));
    }

    @Test
    void teamErrors() {
        assertThrows(ToolArgException.class, () -> call(FtbTeamsTools.TEAM, Map.of()));
        assertThrows(ToolArgException.class, () -> call(FtbTeamsTools.TEAM, Map.of("team", "a", "player", "b")));
        assertThrows(ToolArgException.class, () -> call(FtbTeamsTools.TEAM, Map.of("team", "  ")));
        assertThrows(ToolArgException.class, () -> call(FtbTeamsTools.TEAM, Map.of("bogus", 1)));
        assertThrows(ToolNotAvailableException.class, () -> call(FtbTeamsTools.TEAM, Map.of("team", "nobody")));
        ToolNotAvailableException many = assertThrows(ToolNotAvailableException.class,
                () -> call(FtbTeamsTools.TEAM, Map.of("team", "twin")));
        assertTrue(many.getMessage().contains(TWIN1.id()) && many.getMessage().contains(TWIN2.id()));
        assertTrue(many.getMessage().contains("ftb_list_teams"));
    }

    @Test
    void descriptorsAreReadOnlyGroupMembers() {
        assertEquals(List.of("ftb_list_teams", "ftb_team"), tools.tools().stream().map(ToolDescriptor::name).toList());
        assertFalse(tools.tools().isEmpty());
        assertEquals(dev.ccc.stevesmcp.core.port.Capability.FTB_TEAMS, tools.capability());
    }
}
