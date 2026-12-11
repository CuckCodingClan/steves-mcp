package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.requestable.RequestTag;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.colony.requestsystem.requestable.Tool;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import static dev.ccc.stevesmcp.core.port.colonies.ColonyReader.MAX_REQUEST_STACKS;

/** Maps only the selected request rows, without GUI stack expansion or get-or-create name lookups. */
final class RequestMapper {
    private RequestMapper() {
    }

    static String id(IRequest<?> request) {
        return String.valueOf(request.getId().getIdentifier());
    }

    static Page<RequestInfo> page(IColony colony, List<IRequest<?>> requests, int offset, int limit) {
        requests.sort(Comparator.comparing(RequestMapper::id));
        Page<IRequest<?>> page = Page.of(requests, offset, limit);
        List<RequestInfo> items = new ArrayList<>();
        for (IRequest<?> request : page.items()) {
            try {
                items.add(map(colony, request));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Page<>(items, page.total(), page.offset(), page.hasMore());
    }

    private static RequestInfo map(IColony colony, IRequest<?> request) {
        RequestState state = request.getState();
        var requested = request.getRequest();
        long amount = requested instanceof IDeliverable d ? d.getCount() : 0;
        ILocation location = request.getRequester().getLocation();
        BlockPos at = location == null ? null : location.getInDimensionLocation();
        String dimension = location == null || colony.getDimension().equals(location.getDimension())
                ? null : location.getDimension().location().toString();
        IBuilding hut = at == null || dimension != null ? null : colony.getServerBuildingManager().getBuilding(at);
        String requester = hut == null ? null : requesterName(colony, hut, request);
        String tag = requested instanceof RequestTag t ? t.getTag().location().toString() : null;
        String description = requested instanceof Tool t
                ? t.getEquipmentType().getDisplayName().getString() + " (levels " + t.getMinLevel() + "–" + t.getMaxLevel() + ")"
                : request.getShortDisplayString().getString();
        List<ItemStack> explicit = requested instanceof Stack s ? List.of(s.getStack())
                : requested instanceof StackList s ? s.getStacks() : List.of();
        List<ItemCount> items = new ArrayList<>();
        for (int i = 0; i < Math.min(explicit.size(), MAX_REQUEST_STACKS); i++) {
            ItemStack stack = explicit.get(i);
            if (!stack.isEmpty()) {
                String name = stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString() : null;
                items.add(new ItemCount(Mc.itemId(stack), amount, name));
            }
        }
        return new RequestInfo(id(request), state.name(), phase(state), requested.getClass().getSimpleName(),
                requester, Mc.pos(at), dimension, hut == null ? null : Mc.buildingType(hut),
                description, tag, items, amount, explicit.size() > MAX_REQUEST_STACKS);
    }

    private static String requesterName(IColony colony, IBuilding hut, IRequest<?> request) {
        var store = RequestStores.building(colony.getRequestManager(), hut);
        if (store != null) {
            Integer citizenId = store.getCitizensByRequest().get(request.getId());
            if (citizenId != null && citizenId >= 0) {
                var citizen = colony.getCitizenManager().getCivilian(citizenId);
                if (citizen != null) {
                    return citizen.getName();
                }
            }
        }
        return hut.getBuildingDisplayName();
    }

    /** Null when the request cannot be honestly assigned to one item id. Do not count every alternative. */
    static ItemCount concreteItem(IRequest<?> request) {
        var requested = request.getRequest();
        ItemStack stack = requested instanceof Stack s ? s.getStack()
                : requested instanceof StackList s && s.getStacks().size() == 1 ? s.getStacks().getFirst() : ItemStack.EMPTY;
        return stack.isEmpty() ? null : new ItemCount(Mc.itemId(stack), ((IDeliverable) requested).getCount());
    }

    static Phase phase(RequestState s) {
        return switch (s) {
            case CREATED, REPORTED, ASSIGNING, ASSIGNED -> Phase.OPEN;
            case IN_PROGRESS, FOLLOWUP_IN_PROGRESS -> Phase.IN_PROGRESS;
            default -> Phase.DONE;
        };
    }
}
