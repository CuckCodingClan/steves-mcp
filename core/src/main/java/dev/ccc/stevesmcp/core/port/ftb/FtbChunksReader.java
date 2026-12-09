package dev.ccc.stevesmcp.core.port.ftb;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;
import java.util.Optional;

/** Read access to FTB Chunks claims. Throws ToolNotAvailableException when the claim manager is not up. */
public interface FtbChunksReader extends FtbTeamResolver {

    /**
     * The claim of one chunk. A map lookup: it never loads a chunk.
     *
     * @throws dev.ccc.stevesmcp.core.tool.ToolNotAvailableException for a dimension the server does not have
     */
    ChunkClaim claimAt(String dimension, int chunkX, int chunkZ);

    /** Current block position of a player by name or UUID, only if online. */
    Optional<BlockPosition> onlinePlayerPosition(String player);

    /** Claims of a team (by uuid); empty when the team does not exist. */
    Optional<TeamClaims> teamClaims(String teamId);

    /**
     * @param team                the owning team; null when the chunk is not claimed
     * @param forceLoaded         the claim's force-load flag
     * @param actuallyForceLoaded flag set and the team may force-load while offline
     * @param claimedAtMillis     epoch milliseconds, 0 when unclaimed
     * @param forceLoadedSinceMillis epoch milliseconds, 0 when not force-loaded
     */
    record ChunkClaim(boolean claimed, TeamRef team, boolean forceLoaded, boolean actuallyForceLoaded,
                      long claimedAtMillis, long forceLoadedSinceMillis) {

        public static ChunkClaim unclaimed() {
            return new ChunkClaim(false, null, false, false, 0, 0);
        }
    }

    record ClaimedPos(int chunkX, int chunkZ, boolean forceLoaded) {
    }

    record DimensionClaims(String dimension, List<ClaimedPos> chunks) {

        public DimensionClaims {
            chunks = List.copyOf(chunks);
        }
    }

    /**
     * Limits and extras are null when FTB Chunks does not know them (cached limit still -1, or the team has no
     * claims so no data object exists and none is created for a read).
     *
     * @param limitsExempt server teams are not limited
     */
    record TeamClaims(TeamRef team, boolean limitsExempt, Integer maxClaimChunks, Integer maxForceLoadChunks,
                      Integer extraClaimChunks, Integer extraForceLoadChunks, Boolean offlineForceLoading,
                      List<DimensionClaims> dimensions) {

        public TeamClaims {
            dimensions = List.copyOf(dimensions);
        }
    }
}
