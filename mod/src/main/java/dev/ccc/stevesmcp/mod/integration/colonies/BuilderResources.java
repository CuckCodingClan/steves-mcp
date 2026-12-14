package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.core.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.core.colony.buildings.utils.BuildingBuilderResource;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.ResourceNeed;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * The one place that uses MineColonies <em>core</em> classes (not the API) for the builder's resources: internal
 * class {@code AbstractBuildingStructureBuilder.getNeededResources()} (public method, read-only unmodifiable view of
 * the resources module) and {@code BuildingBuilderResource} getters. If a MineColonies update changes them,
 * {@link #resources} returns a result with {@code resources == null} and a note, and the work order tool still
 * answers. Every entry is returned; the tools decide what counts as short.
 *
 * <p>Read-only: it reads the builder's cached resource list. MineColonies refreshes the "available" figures
 * only when a player opens the builder's window, so they can be a little old; "needed" is exact.
 */
final class BuilderResources {

    record Result(List<ResourceNeed> resources, String note) {
    }

    private BuilderResources() {
    }

    static Result resources(IColony colony, IServerWorkOrder order) {
        if (!order.isClaimed()) {
            return new Result(null, "not claimed by a builder");
        }
        try {
            BlockPos hut = order.getClaimedBy();
            IBuilding builder = colony.getServerBuildingManager().getBuilding(hut);
            if (!(builder instanceof AbstractBuildingStructureBuilder structure)) {
                return new Result(null, "claiming building is not a builder");
            }
            List<ResourceNeed> out = new ArrayList<>();
            for (BuildingBuilderResource r : structure.getNeededResources().values()) {
                out.add(new ResourceNeed(Mc.itemId(r.getItemStack()), r.getAmount(), r.getAvailable(),
                        r.getAmountInDelivery(), r.getAvailabilityStatus().name()));
            }
            return new Result(out, null);
        } catch (Exception | LinkageError e) {
            return new Result(null, "builder resources could not be read (MineColonies internals differ: "
                    + e.getClass().getSimpleName() + ")");
        }
    }
}
