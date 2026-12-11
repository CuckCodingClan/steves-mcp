package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.*;
import dev.ccc.stevesmcp.core.port.colonies.RequestedItemTotals;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** Bounded scans of the existing request index; item grouping does not render request rows. */
final class RequestReads {
    private static final int MAX_SCAN = 4096;
    private static final String UNAVAILABLE = "request_store_unavailable";
    private static final String SCAN_LIMIT = "request_scan_limit";

    private RequestReads() {
    }

    record Count(Integer open, String truncatedReason) {
    }

    static Count countOpen(IColony colony) {
        int[] open = {0};
        String cut = scan(colony, (request, phase) -> {
            if (phase == Phase.OPEN) {
                open[0]++;
            }
        });
        return new Count(UNAVAILABLE.equals(cut) ? null : open[0], cut);
    }

    static RequestPage<RequestInfo> page(IColony colony, Phase wanted, BlockPos hut, int offset, int limit) {
        List<IRequest<?>> selected = new ArrayList<>();
        String cut = scan(colony, (request, phase) -> {
            if (wanted != null && wanted != phase) {
                return;
            }
            if (hut != null) {
                var location = request.getRequester().getLocation();
                if (phase == Phase.DONE || location == null || !colony.getDimension().equals(location.getDimension())
                        || !hut.equals(location.getInDimensionLocation())) {
                    return;
                }
            }
            selected.add(request);
        });
        return new RequestPage<>(RequestMapper.page(colony, selected, offset, limit), cut, 0);
    }

    static RequestPage<ItemCount> grouped(IColony colony, Phase wanted, int offset, int limit) {
        var totals = new RequestedItemTotals();
        String cut = scan(colony, (request, phase) -> {
            if (phase != Phase.DONE && (wanted == null || phase == wanted)) {
                totals.add(RequestMapper.concreteItem(request));
            }
        });
        return totals.page(offset, limit, cut);
    }

    private static String scan(IColony colony, Visitor visitor) {
        var store = RequestStores.identities(colony.getRequestManager());
        if (store == null) {
            return UNAVAILABLE;
        }
        int visited = 0;
        for (IRequest<?> request : store.getIdentities().values()) {
            if (visited++ >= MAX_SCAN) {
                return SCAN_LIMIT;
            }
            try {
                visitor.accept(request, RequestMapper.phase(request.getState()));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return null;
    }

    @FunctionalInterface
    private interface Visitor {
        void accept(IRequest<?> request, Phase phase);
    }
}
