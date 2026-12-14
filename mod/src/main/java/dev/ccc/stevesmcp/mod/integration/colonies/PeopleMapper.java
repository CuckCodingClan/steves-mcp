package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.entity.ai.JobStatus;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.util.constant.CitizenConstants;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.BuildingInfo;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.CitizenInfo;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.CitizenStatus;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.Worker;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;

/** Maps MineColonies citizens and buildings (server classes only) to port records. */
final class PeopleMapper {

    private PeopleMapper() {
    }

    static String jobId(ICitizenData c) {
        if (c.getJob() == null) {
            return null;
        }
        var entry = c.getJob().getJobRegistryEntry();
        return entry == null ? Ids.UNREGISTERED + c.getJob().getClass().getName() : Ids.text(entry.getKey());
    }

    /**
     * Public API reads only ({@code ICitizenData} getters, {@code JobStatus}, {@code CitizenConstants}); see
     * {@link CitizenStatus} for the meaning of each filter.
     */
    static boolean has(ICitizenData c, CitizenStatus status) {
        return switch (status) {
            case IDLE -> c.getJob() != null && c.getJobStatus() != JobStatus.WORKING;
            case SICK -> c.getCitizenDiseaseHandler().isSick();
            case HUNGRY -> c.getSaturation() < CitizenConstants.LOW_SATURATION;
            case HOMELESS -> c.getHomeBuilding() == null;
            case UNEMPLOYED -> !c.isChild() && c.getJob() == null;
        };
    }

    static CitizenInfo citizen(IColony colony, ICitizenData c, boolean detail) {
        IBuilding work = c.getWorkBuilding();
        IBuilding home = detail ? c.getHomeBuilding() : null;
        Map<String, Integer> skills = new LinkedHashMap<>();
        if (detail) {
            for (Skill s : Skill.values()) {
                skills.put(s.name(), c.getCitizenSkillHandler().getLevel(s));
            }
        }
        // Health lives on the entity only; null when the citizen is not loaded.
        Float health = detail ? c.getEntity().map(e -> (Float) e.getHealth()).orElse(null) : null;
        VisibleCitizenStatus status = c.getStatus();
        return new CitizenInfo(c.getId(), c.getName(), detail && c.isFemale(), detail && c.isChild(), jobId(c),
                work == null ? null : Mc.buildingType(work),
                !detail || work == null ? null : Mc.pos(work.getID()), home == null ? null : Mc.pos(home.getID()), skills,
                c.getCitizenHappinessHandler().getHappiness(colony, c), health, detail ? c.getSaturation() : 0,
                status == null ? null : status.getTranslationKey(),
                c.getJobStatus() == null ? null : c.getJobStatus().name(),
                c.getCitizenDiseaseHandler().isSick(), detail && c.isAsleep(), detail ? Mc.pos(c.getLastPosition()) : null);
    }

    static BuildingInfo building(IColony colony, IBuilding b) {
        List<Worker> workers = new ArrayList<>();
        for (ICitizenData c : b.getAllAssignedCitizen()) {
            workers.add(new Worker(c.getId(), c.getName()));
        }
        workers.sort((x, y) -> Integer.compare(x.id(), y.id()));
        return new BuildingInfo(Mc.buildingType(b), b.getSchematicName(),
                b.getCustomName(), b.getBuildingLevel(), b.getMaxBuildingLevel(), Mc.pos(b.getID()),
                b.getStructurePack(), workers, b.isBuilt(), upgrading(colony, b));
    }

    /** An upgrade work order exists for the hut. (MineColonies has no "upgrading" flag; this is the closest.) */
    private static boolean upgrading(IColony colony, IBuilding b) {
        BlockPos id = b.getID();
        for (IServerWorkOrder w : colony.getWorkManager().getWorkOrders().values()) {
            if (w.getWorkOrderType() == WorkOrderType.UPGRADE && id.equals(w.getLocation())) {
                return true;
            }
        }
        return false;
    }
}
