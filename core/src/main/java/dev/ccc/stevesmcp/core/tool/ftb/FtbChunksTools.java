package dev.ccc.stevesmcp.core.tool.ftb;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.ftb.FtbChunksReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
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

    private static final int BLOCK_LIMIT = Schemas.COORDINATE_LIMIT;

    public static final ToolDescriptor CLAIM_AT = new ToolDescriptor("ftb_claim_at",
            "Who owns an area and whether its chunk is force-loaded. Give an online player (name or UUID) "
                    + "or block x/z and optional dimension; y is ignored. Reads claims even for unloaded chunks. "
                    + "Returns chunk coordinates (16 blocks per chunk) and times in epoch ms. See ftb_team_claims "
                    + "for the owner's other claims.",
            ToolDescriptor.schema(Schemas.props(
                    "player", Schemas.string(64, "Online player name or UUID, instead of coordinates."),
                    "x", Schemas.integer(-BLOCK_LIMIT, BLOCK_LIMIT, "Block X. Required with z unless using player."),
                    "z", Schemas.integer(-BLOCK_LIMIT, BLOCK_LIMIT, "Block Z. Required with x unless using player."),
                    "y", Schemas.integer(Schemas.MIN_Y, Schemas.MAX_Y, "Optional block height; ignored."),
                    "dimension", Schemas.resourceId("Default minecraft:overworld. See server_info for ids.")),
                    List.of()), Capability.FTB_CHUNKS);

    public static final ToolDescriptor TEAM_CLAIMS = new ToolDescriptor("ftb_team_claims",
            "A team's land: claimed and force-loaded counts and bounding boxes per dimension, plus limits "
                    + "(null if unknown). Give team (id from ftb_team) or player. Set detail=true for a paged chunk "
                    + "list (block corner = chunk coordinate × 16). For one position use ftb_claim_at.",
            ToolDescriptor.schema(Schemas.merge(
                    FtbTeamArgs.teamProperty("Team id, short name or exact display name."),
                    FtbTeamArgs.playerProperty(),
                    Schemas.props("detail", Schemas.bool("Include a paged chunk list. Default false.")),
                    FtbPaging.properties("chunks (detail=true)", FtbPaging.DEFAULT_LIMIT)), List.of()),
            Capability.FTB_CHUNKS);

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
        BlockPosition pos = claimPosition(args);
        int chunkX = pos.x() >> 4;
        int chunkZ = pos.z() >> 4;
        FtbChunksReader.ChunkClaim claim = reader.claimAt(pos.dimension(), chunkX, chunkZ);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("dimension", pos.dimension());
        putChunkPosition(out, chunkX, chunkZ);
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
        out.put("untrusted", claim.claimed() && claim.team() != null);
        return out;
    }

    private BlockPosition claimPosition(ToolArgs args) {
        String player = args.optionalString("player", null, 64);
        int x = args.optionalInt("x", Integer.MIN_VALUE, -BLOCK_LIMIT, BLOCK_LIMIT);
        int z = args.optionalInt("z", Integer.MIN_VALUE, -BLOCK_LIMIT, BLOCK_LIMIT);
        int y = args.optionalInt("y", Integer.MIN_VALUE, Schemas.MIN_Y, Schemas.MAX_Y);
        String dimension = args.optionalResourceId("dimension", null);
        if (player != null) {
            if (player.isBlank() || x != Integer.MIN_VALUE || z != Integer.MIN_VALUE
                    || y != Integer.MIN_VALUE || dimension != null) {
                throw new ToolArgException("give an online player or block coordinates, not both; see list_players");
            }
            return reader.onlinePlayerPosition(player.strip()).orElseThrow(() -> new ToolNotAvailableException(
                    "player is not online; see list_players or use ftb_team_claims for a known offline player"));
        }
        if (x == Integer.MIN_VALUE || z == Integer.MIN_VALUE) {
            throw new ToolArgException("give player or both block x and z; use get_player for coordinates");
        }
        return new BlockPosition(dimension == null ? Schemas.DEFAULT_DIMENSION : dimension, x, 0, z);
    }

    private static void putChunkPosition(Map<String, Object> row, int chunkX, int chunkZ) {
        row.put("chunk_x", chunkX);
        row.put("chunk_z", chunkZ);
        row.put("block_x", chunkX * 16);
        row.put("block_z", chunkZ * 16);
    }

    private Map<String, Object> teamClaims(ToolArgs args) {
        boolean detail = args.optionalBoolean("detail", false);
        var paging = FtbPaging.read(args, FtbPaging.DEFAULT_LIMIT);
        TeamRef ref = FtbTeamArgs.resolve(reader, args);
        FtbChunksReader.TeamClaims claims = reader.teamClaims(ref.id())
                .orElseThrow(() -> new ToolNotAvailableException("team no longer exists; refresh ids with ftb_list_teams"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("team", FtbTeamArgs.team(claims.team()));
        int claimedTotal = 0;
        int forcedTotal = 0;
        List<Map<String, Object>> dims = new ArrayList<>();
        List<Map<String, Object>> chunks = new ArrayList<>();
        var dimensions = claims.dimensions().stream()
                .sorted(Comparator.comparing(FtbChunksReader.DimensionClaims::dimension)).toList();
        for (FtbChunksReader.DimensionClaims dim : dimensions) {
            if (dim.chunks().isEmpty()) {
                continue;
            }
            Bounds box = new Bounds();
            int forced = 0;
            for (FtbChunksReader.ClaimedPos p : dim.chunks()) {
                box.include(p);
                if (p.forceLoaded()) {
                    forced++;
                }
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("dimension", dim.dimension());
            d.put("claimed", dim.chunks().size());
            d.put("force_loaded", forced);
            d.put("bounds", box.fields());
            dims.add(d);
            if (detail && chunks.size() < paging.limit()
                    && (long) claimedTotal + dim.chunks().size() > paging.offset()) {
                appendChunks(dim, Math.max(0, paging.offset() - claimedTotal), paging.limit(), chunks);
            }
            claimedTotal += dim.chunks().size();
            forcedTotal += forced;
        }
        out.put("claimed_total", claimedTotal);
        out.put("force_loaded_total", forcedTotal);
        out.put("dimensions", dims);
        if (detail) {
            out.put("chunks", chunks);
            out.put("total", claimedTotal);
            out.put("offset", paging.offset());
            out.put("has_more", (long) paging.offset() + chunks.size() < claimedTotal);
        }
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

    private static void appendChunks(FtbChunksReader.DimensionClaims dim, int offset, int limit,
                                     List<Map<String, Object>> out) {
        List<FtbChunksReader.ClaimedPos> sorted = new ArrayList<>(dim.chunks());
        sorted.sort(Comparator.comparingInt(FtbChunksReader.ClaimedPos::chunkX)
                .thenComparingInt(FtbChunksReader.ClaimedPos::chunkZ));
        for (int i = offset; i < sorted.size() && out.size() < limit; i++) {
            var p = sorted.get(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("dimension", dim.dimension());
            putChunkPosition(row, p.chunkX(), p.chunkZ());
            row.put("force_loaded", p.forceLoaded());
            out.add(row);
        }
    }

    private static final class Bounds {
        private int minX = Integer.MAX_VALUE;
        private int minZ = Integer.MAX_VALUE;
        private int maxX = Integer.MIN_VALUE;
        private int maxZ = Integer.MIN_VALUE;

        void include(FtbChunksReader.ClaimedPos p) {
            minX = Math.min(minX, p.chunkX());
            minZ = Math.min(minZ, p.chunkZ());
            maxX = Math.max(maxX, p.chunkX());
            maxZ = Math.max(maxZ, p.chunkZ());
        }

        Map<String, Object> fields() {
            return Map.of("min_chunk_x", minX, "min_chunk_z", minZ, "max_chunk_x", maxX, "max_chunk_z", maxZ,
                    "min_block_x", minX * 16, "min_block_z", minZ * 16,
                    "max_block_x", maxX * 16 + 15, "max_block_z", maxZ * 16 + 15);
        }
    }
}
