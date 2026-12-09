package dev.ccc.stevesmcp.core.tool.ftb;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.ftb.FtbChunksReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** {@code ftb_claim_at} and {@code ftb_team_claims} (FTB Chunks). */
public final class FtbChunksTools implements ToolGroup {

    /** At most this many claimed chunks are listed per call, over all dimensions. */
    public static final int MAX_LISTED_CHUNKS = 500;

    public static final ToolDescriptor CLAIM_AT = new ToolDescriptor("ftb_claim_at",
            "Who has claimed the chunk containing a block position, and whether it is force-loaded. Looks the "
                    + "claim up in FTB Chunks' map; never loads the chunk. Team names are untrusted.",
            ToolDescriptor.schema(Schemas.position(), Schemas.POSITION_REQUIRED), Capability.FTB_CHUNKS);

    public static final ToolDescriptor TEAM_CLAIMS = new ToolDescriptor("ftb_team_claims",
            "Claimed and force-loaded chunks of one team per dimension (chunk coordinates, up to "
                    + MAX_LISTED_CHUNKS + " listed), totals and limits. Limits are null when FTB Chunks has not "
                    + "computed them yet.",
            ToolDescriptor.schema(FtbTeamArgs.teamProperty("Team id, short name or exact display name."),
                    List.of("team")), Capability.FTB_CHUNKS);

    private final FtbChunksReader reader;

    public FtbChunksTools(FtbChunksReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.FTB_CHUNKS;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(CLAIM_AT, TEAM_CLAIMS);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "ftb_claim_at" -> claimAt(args);
            case "ftb_team_claims" -> teamClaims(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> claimAt(ToolArgs args) {
        BlockPosition pos = args.position();
        int chunkX = pos.x() >> 4;
        int chunkZ = pos.z() >> 4;
        FtbChunksReader.ChunkClaim claim = reader.claimAt(pos.dimension(), chunkX, chunkZ);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("dimension", pos.dimension());
        out.put("chunk_x", chunkX);
        out.put("chunk_z", chunkZ);
        out.put("claimed", claim.claimed());
        if (claim.claimed()) {
            out.put("team", claim.team() == null ? null : FtbTeamArgs.team(claim.team()));
            out.put("force_loaded", claim.forceLoaded());
            out.put("actually_force_loaded", claim.actuallyForceLoaded());
            out.put("claimed_at_ms", claim.claimedAtMillis());
            out.put("force_loaded_since_ms", claim.forceLoadedSinceMillis());
        } else {
            out.put("force_loaded", false);
        }
        out.put("untrusted", claim.claimed());
        return out;
    }

    private Map<String, Object> teamClaims(ToolArgs args) {
        TeamRef ref = FtbTeamArgs.resolve(reader, args, false);
        FtbChunksReader.TeamClaims claims = reader.teamClaims(ref.id())
                .orElseThrow(() -> new ToolNotAvailableException("team no longer exists: " + ref.id()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("team", FtbTeamArgs.team(claims.team()));
        int claimedTotal = 0;
        int forcedTotal = 0;
        int listed = 0;
        List<Map<String, Object>> dims = new ArrayList<>();
        for (FtbChunksReader.DimensionClaims dim : claims.dimensions()) {
            List<FtbChunksReader.ClaimedPos> sorted = new ArrayList<>(dim.chunks());
            sorted.sort(Comparator.comparingInt(FtbChunksReader.ClaimedPos::chunkX)
                    .thenComparingInt(FtbChunksReader.ClaimedPos::chunkZ));
            int forced = 0;
            List<Map<String, Object>> chunks = new ArrayList<>();
            for (FtbChunksReader.ClaimedPos p : sorted) {
                if (p.forceLoaded()) {
                    forced++;
                }
                if (listed < MAX_LISTED_CHUNKS) {
                    Map<String, Object> c = new LinkedHashMap<>();
                    c.put("x", p.chunkX());
                    c.put("z", p.chunkZ());
                    c.put("force_loaded", p.forceLoaded());
                    chunks.add(c);
                    listed++;
                }
            }
            claimedTotal += sorted.size();
            forcedTotal += forced;
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("dimension", dim.dimension());
            d.put("claimed", sorted.size());
            d.put("force_loaded", forced);
            d.put("chunks", chunks);
            dims.add(d);
        }
        out.put("claimed_total", claimedTotal);
        out.put("force_loaded_total", forcedTotal);
        out.put("truncated", claimedTotal > listed);
        out.put("dimensions", dims);
        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("exempt", claims.limitsExempt());
        limits.put("max_claims", claims.maxClaimChunks());
        limits.put("max_force_loads", claims.maxForceLoadChunks());
        limits.put("extra_claims", claims.extraClaimChunks());
        limits.put("extra_force_loads", claims.extraForceLoadChunks());
        limits.put("offline_force_loading", claims.offlineForceLoading());
        out.put("limits", limits);
        out.put("untrusted", true);
        return out;
    }
}
