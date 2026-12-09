package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.core.colony.requestsystem.management.IStandardRequestManager;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.Phase;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.RequestInfo;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;

/** Reads the requests of a colony's request manager into {@link RequestInfo}. Server thread only. */
final class RequestMapper {

    private RequestMapper() {
    }

    /**
     * Every request the manager holds. The complete list is the request identities data store, which is a
     * MineColonies core class; if that is gone or changed, falls back to the requests of the player and the
     * retrying resolver (the same two lists Advanced Peripherals reads).
     */
    static List<IRequest<?>> all(IRequestManager rm) {
        List<IRequest<?>> out = new ArrayList<>();
        try {
            if (rm instanceof IStandardRequestManager standard) {
                out.addAll(new ArrayList<>(standard.getRequestIdentitiesDataStore().getIdentities().values()));
                return out;
            }
        } catch (Exception | LinkageError e) {
            out.clear();
        }
        Set<IToken<?>> tokens = new LinkedHashSet<>();
        tokens.addAll(rm.getPlayerResolver().getAllAssignedRequests());
        tokens.addAll(rm.getRetryingRequestResolver().getAllAssignedRequests());
        for (IToken<?> token : tokens) {
            IRequest<?> r = lookup(rm, token);
            if (r != null) {
                out.add(r);
            }
        }
        return out;
    }

    /** {@code getRequestForToken} throws or returns null for stale tokens. */
    static IRequest<?> lookup(IRequestManager rm, IToken<?> token) {
        try {
            return rm.getRequestForToken(token);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static List<RequestInfo> of(IColony colony, Collection<IRequest<?>> requests) {
        IRequestManager rm = colony.getRequestManager();
        List<RequestInfo> out = new ArrayList<>();
        for (IRequest<?> r : requests) {
            if (r == null) {
                continue;
            }
            try {
                out.add(map(colony, rm, r));
            } catch (RuntimeException | LinkageError e) {
                // One odd request must not fail the whole list.
                Skipped.one(e);
            }
        }
        out.sort((a, b) -> a.id().compareTo(b.id()));
        return out;
    }

    private static RequestInfo map(IColony colony, IRequestManager rm, IRequest<?> r) {
        RequestState state = r.getState();
        String requester = null;
        BlockPos at = null;
        String building = null;
        try {
            requester = r.getRequester().getRequesterDisplayName(rm, r).getString();
            at = r.getRequester().getLocation().getInDimensionLocation();
            IBuilding b = colony.getServerBuildingManager().getBuilding(at);
            if (b != null) {
                building = Mc.buildingType(b);
            }
        } catch (RuntimeException e) {
            // keep what we have
        }
        long amount = r.getRequest() instanceof IDeliverable d ? d.getCount() : 0;
        String description = r.getShortDisplayString().getString();
        return new RequestInfo(String.valueOf(r.getId().getIdentifier()), state.name(), phase(state),
                r.getRequest().getClass().getSimpleName(), requester, Mc.pos(at), building, description,
                Mc.stacks(r.getDisplayStacks()), amount);
    }

    static Phase phase(RequestState s) {
        return switch (s) {
            case CREATED, REPORTED, ASSIGNING, ASSIGNED -> Phase.OPEN;
            case IN_PROGRESS, FOLLOWUP_IN_PROGRESS -> Phase.IN_PROGRESS;
            default -> Phase.DONE;
        };
    }
}
