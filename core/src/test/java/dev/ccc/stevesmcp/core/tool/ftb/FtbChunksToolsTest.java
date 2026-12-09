package dev.ccc.stevesmcp.core.tool.ftb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.ftb.FtbChunksReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FtbChunksToolsTest {

    static final TeamRef CREW = new TeamRef("11111111-0000-0000-0000-000000000001", "The Crew", "The_Crew#11111111", "party");
    static final TeamRef SPAWN = new TeamRef("22222222-0000-0000-0000-000000000002", "Spawn", "Spawn#22222222", "server");
    static final List<TeamRef> TEAMS = List.of(CREW, SPAWN);

    static class FakeChunks implements FtbChunksReader {
        int chunksPerDim = 3;
        String lastDimension;
        int lastX;
        int lastZ;

        @Override
        public ChunkClaim claimAt(String dimension, int chunkX, int chunkZ) {
            lastDimension = dimension;
            lastX = chunkX;
            lastZ = chunkZ;
            if (dimension.equals("mod:void")) {
                throw new ToolNotAvailableException("unknown dimension " + dimension);
            }
            if (chunkX == 0 && chunkZ == 0) {
                return new ChunkClaim(true, CREW, true, false, 1000L, 2000L);
            }
            return ChunkClaim.unclaimed();
        }

        @Override
        public Optional<BlockPosition> onlinePlayerPosition(String player) {
            return player.equalsIgnoreCase("Alice")
                    ? Optional.of(new BlockPosition("minecraft:the_nether", -1, 42, -17)) : Optional.empty();
        }

        @Override
        public Optional<TeamClaims> teamClaims(String teamId) {
            if (teamId.equals(SPAWN.id())) {
                return Optional.of(new TeamClaims(SPAWN, true, null, null, null, null, null, List.of()));
            }
            List<ClaimedPos> chunks = new ArrayList<>();
            for (int i = chunksPerDim - 1; i >= 0; i--) {
                chunks.add(new ClaimedPos(i, 5, i == 0));
            }
            return Optional.of(new TeamClaims(CREW, false, null, 4, 2, 0, true,
                    List.of(new DimensionClaims("minecraft:overworld", chunks),
                            new DimensionClaims("minecraft:the_nether", List.of(new ClaimedPos(9, 9, false))))));
        }

        @Override
        public List<TeamRef> findTeams(String query) {
            return FtbTeamsToolsTest.find(TEAMS, query);
        }

        @Override
        public List<TeamRef> findTeamsOfPlayer(String player) {
            return player.equalsIgnoreCase("Alice") ? List.of(CREW) : List.of();
        }
    }

    private final FakeChunks reader = new FakeChunks();
    private final FtbChunksTools tools = new FtbChunksTools(reader);

    private Map<String, Object> call(ToolDescriptor tool, Map<String, Object> args) {
        return tools.call(tool.name(), ToolArgs.of(args, tool));
    }

    @Test
    void claimAtClaimedChunk() {
        Map<String, Object> out = call(FtbChunksTools.CLAIM_AT, Map.of("x", 5, "y", 64, "z", 15));
        assertEquals(true, out.get("claimed"));
        assertEquals("minecraft:overworld", reader.lastDimension);
        assertEquals("The Crew", ((Map<?, ?>) out.get("team")).get("name"));
        assertEquals(true, out.get("force_loaded"));
        assertEquals(false, out.get("actually_force_loaded"));
        assertEquals(1000L, out.get("claimed_at_ms"));
        assertEquals(true, out.get("untrusted"));
    }

    @Test
    void claimAtUsesChunkCoordinatesWithFloorForNegatives() {
        call(FtbChunksTools.CLAIM_AT, Map.of("x", -1, "y", 0, "z", -17, "dimension", "minecraft:the_nether"));
        assertEquals(-1, reader.lastX);
        assertEquals(-2, reader.lastZ);
        assertEquals("minecraft:the_nether", reader.lastDimension);
    }

    @Test
    void claimAtUnclaimed() {
        Map<String, Object> out = call(FtbChunksTools.CLAIM_AT, Map.of("x", 1000, "y", 64, "z", 1000));
        assertEquals(false, out.get("claimed"));
        assertEquals(false, out.get("force_loaded"));
        assertEquals(false, out.get("untrusted"));
        assertTrue(!out.containsKey("team"));
    }

    @Test
    void claimAtUsesOnlinePlayerAndReportsBlockCorner() {
        Map<String, Object> out = call(FtbChunksTools.CLAIM_AT, Map.of("player", " Alice "));
        assertEquals("minecraft:the_nether", out.get("dimension"));
        assertEquals(-1, out.get("chunk_x"));
        assertEquals(-2, out.get("chunk_z"));
        assertEquals(-16, out.get("block_x"));
        assertEquals(-32, out.get("block_z"));
    }

    @Test
    void claimAtErrors() {
        assertThrows(ToolArgException.class, () -> call(FtbChunksTools.CLAIM_AT, Map.of("x", 1)));
        var offline = assertThrows(ToolNotAvailableException.class,
                () -> call(FtbChunksTools.CLAIM_AT, Map.of("player", "offline")));
        assertTrue(offline.getMessage().contains("list_players"));
        assertThrows(ToolArgException.class,
                () -> call(FtbChunksTools.CLAIM_AT, Map.of("player", "Alice", "dimension", "minecraft:overworld")));
        assertThrows(ToolNotAvailableException.class,
                () -> call(FtbChunksTools.CLAIM_AT, Map.of("x", 1, "z", 1, "dimension", "mod:void")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void teamClaimsTotalsLimitsAndOrder() {
        Map<String, Object> out = call(FtbChunksTools.TEAM_CLAIMS, Map.of("team", "the crew"));
        assertEquals(4, out.get("claimed_total"));
        assertEquals(1, out.get("force_loaded_total"));
        assertTrue(!out.containsKey("chunks"));
        assertTrue(!out.containsKey("has_more"));
        List<Map<String, Object>> dims = (List<Map<String, Object>>) out.get("dimensions");
        assertEquals(2, dims.size());
        assertEquals("minecraft:overworld", dims.getFirst().get("dimension"));
        assertEquals(3, dims.getFirst().get("claimed"));
        assertEquals(1, dims.getFirst().get("force_loaded"));
        Map<?, ?> bounds = (Map<?, ?>) dims.getFirst().get("bounds");
        assertEquals(0, bounds.get("min_chunk_x"));
        assertEquals(2, bounds.get("max_chunk_x"));
        assertEquals(80, bounds.get("min_block_z"));
        assertEquals(47, bounds.get("max_block_x"));
        Map<String, Object> limits = (Map<String, Object>) out.get("limits");
        assertNull(limits.get("max_claims"));
        assertEquals(4, limits.get("max_force_loads"));
        assertEquals(false, limits.get("exempt"));
        assertEquals(true, out.get("untrusted"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void teamClaimsPageCrossesDimensionsAndCapsRows() {
        reader.chunksPerDim = 700;
        Map<String, Object> defaults = call(FtbChunksTools.TEAM_CLAIMS, Map.of("player", "Alice", "detail", true));
        assertEquals(701, defaults.get("total"));
        assertEquals(true, defaults.get("has_more"));
        assertEquals(25, ((List<?>) defaults.get("chunks")).size());

        Map<String, Object> last = call(FtbChunksTools.TEAM_CLAIMS,
                Map.of("team", CREW.id(), "detail", true, "offset", 699, "limit", 2));
        assertEquals(699, last.get("offset"));
        assertEquals(false, last.get("has_more"));
        var rows = (List<Map<String, Object>>) last.get("chunks");
        assertEquals(2, rows.size());
        assertEquals(699, rows.getFirst().get("chunk_x"));
        assertEquals(5, rows.getFirst().get("chunk_z"));
        assertTrue(!rows.getFirst().containsKey("x"));
        assertEquals("minecraft:the_nether", rows.getLast().get("dimension"));
        assertEquals(144, rows.getLast().get("block_x"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void serverTeamIsExempt() {
        Map<String, Object> out = call(FtbChunksTools.TEAM_CLAIMS, Map.of("team", "Spawn#22222222"));
        assertEquals(0, out.get("claimed_total"));
        assertEquals(true, ((Map<String, Object>) out.get("limits")).get("exempt"));
    }

    @Test
    void teamClaimsErrors() {
        assertThrows(ToolArgException.class, () -> call(FtbChunksTools.TEAM_CLAIMS, Map.of()));
        assertThrows(ToolArgException.class,
                () -> call(FtbChunksTools.TEAM_CLAIMS, Map.of("player", "x", "team", CREW.id())));
        assertThrows(ToolNotAvailableException.class, () -> call(FtbChunksTools.TEAM_CLAIMS, Map.of("player", "x")));
        assertThrows(ToolNotAvailableException.class, () -> call(FtbChunksTools.TEAM_CLAIMS, Map.of("team", "zzz")));
    }
}
