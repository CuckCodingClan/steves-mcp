package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.ftb.FtbChunksReader;
import dev.ccc.stevesmcp.core.port.ftb.TeamRef;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.Team;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * {@link FtbChunksReader} over the FTB Chunks API. Read-only: it never calls {@code getOrCreateData} (which creates
 * and registers a data object) and never {@code updateLimits} (which recomputes and overwrites the cached limits and
 * member data, so it is not a pure read).
 */
final class FtbChunksData implements FtbChunksReader {

    private final MinecraftServer server;

    FtbChunksData(MinecraftServer server) {
        this.server = server;
    }

    private static ClaimedChunkManager manager() {
        FTBChunksAPI.API api = FTBChunksAPI.api();
        if (api == null || !api.isManagerLoaded()) {
            throw new ToolNotAvailableException("FTB Chunks is not ready; check integrations in server_info and retry after startup");
        }
        return api.getManager();
    }

    @Override
    public ChunkClaim claimAt(String dimension, int chunkX, int chunkZ) {
        ClaimedChunkManager cm = manager();
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        ResourceKey<Level> key = id == null ? null : ResourceKey.create(Registries.DIMENSION, id);
        if (key == null || server.getLevel(key) == null) {
            throw new ToolNotAvailableException("no such dimension: " + dimension
                    + "; call server_info with all_dimensions=true for valid ids");
        }
        // A map lookup by chunk position: nothing is loaded or generated.
        ClaimedChunk chunk = cm.getChunk(new ChunkDimPos(key, chunkX, chunkZ));
        if (chunk == null) {
            return ChunkClaim.unclaimed();
        }
        Team team = chunk.getTeamData().getTeam();
        return new ChunkClaim(true, team == null ? null : FtbTeamLookup.ref(team), chunk.isForceLoaded(),
                chunk.isActuallyForceLoaded(), chunk.getTimeClaimed(), chunk.getForceLoadedTime());
    }

    @Override
    public Optional<BlockPosition> onlinePlayerPosition(String player) {
        UUID uuid = FtbTeamLookup.parseUuid(player);
        var players = server.getPlayerList();
        var found = uuid == null ? players.getPlayerByName(player) : players.getPlayer(uuid);
        if (found == null) {
            return Optional.empty();
        }
        var pos = found.blockPosition();
        return Optional.of(new BlockPosition(found.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ()));
    }

    @Override
    public Optional<TeamClaims> teamClaims(String teamId) {
        ClaimedChunkManager cm = manager();
        UUID id = FtbTeamLookup.parseUuid(teamId);
        if (id == null) {
            return Optional.empty();
        }
        Optional<Team> found = FtbTeamLookup.manager().getTeamByID(id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Team team = found.get();
        Map<String, List<ClaimedPos>> byDimension = new LinkedHashMap<>();
        ChunkTeamData data = null;
        for (ClaimedChunk claim : cm.getAllClaimedChunks()) {
            try {
                ChunkTeamData claimData = claim.getTeamData();
                if (!id.equals(claimData.getTeam().getId())) {
                    continue;
                }
                ChunkDimPos pos = claim.getPos();
                ClaimedPos snapshot = new ClaimedPos(pos.x(), pos.z(), claim.isForceLoaded());
                byDimension.computeIfAbsent(pos.dimension().location().toString(), k -> new ArrayList<>())
                        .add(snapshot);
                data = claimData;
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        List<DimensionClaims> dimensions = byDimension.entrySet().stream()
                .map(e -> new DimensionClaims(e.getKey(), e.getValue()))
                .toList();

        // Without a claim there is no data object, and none is created for a read: limits stay unknown.
        // The cached limits start at -1 until FTB Chunks recomputes them; -1 is reported as unknown (null).
        Integer maxClaims = null;
        Integer maxForce = null;
        Integer extraClaims = null;
        Integer extraForce = null;
        Boolean offline = null;
        if (data != null) {
            maxClaims = known(data.getMaxClaimChunks());
            maxForce = known(data.getMaxForceLoadChunks());
            // getExtraClaimChunks() on a party team moves the value to the owner (a write): ask personal teams only.
            if (!team.isPartyTeam()) {
                extraClaims = data.getExtraClaimChunks();
                extraForce = data.getExtraForceLoadChunks();
            }
            offline = data.canDoOfflineForceLoading();
        }
        return Optional.of(new TeamClaims(FtbTeamLookup.ref(team), team.isServerTeam(), maxClaims, maxForce,
                extraClaims, extraForce, offline, dimensions));
    }

    private static Integer known(int limit) {
        return limit < 0 ? null : limit;
    }

    @Override
    public List<TeamRef> findTeams(String query) {
        return FtbTeamLookup.findTeams(query);
    }

    @Override
    public List<TeamRef> findTeamsOfPlayer(String player) {
        return FtbTeamLookup.findTeamsOfPlayer(player);
    }
}
