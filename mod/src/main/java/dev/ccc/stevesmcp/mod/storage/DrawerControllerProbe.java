package dev.ccc.stevesmcp.mod.storage;

import dev.ccc.stevesmcp.core.port.Skipped;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Functional Storage and Sophisticated Storage controllers, identified by class name so there is no compile
 * dependency on either mod. Contents come from the controller's own item handler (the capability), member
 * positions from its public getters by reflection. Extensions and IO blocks are skipped by
 * KnownAggregators in the plain read, so they are never counted next to the controller.
 */
public final class DrawerControllerProbe implements StorageProbe {
    private final boolean functionalStorage;

    public DrawerControllerProbe(boolean functionalStorage) { this.functionalStorage = functionalStorage; }

    public String kind() { return "controller"; }

    private boolean isController(BlockEntity be) {
        for (Class<?> c = be.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            String name = c.getName();
            if (functionalStorage) {
                if (name.equals("com.buuz135.functionalstorage.block.tile.StorageControllerTile")) return true;
            } else if (name.equals("net.p3pp3rf1y.sophisticatedcore.controller.ControllerBlockEntityBase")) {
                return true;
            }
        }
        return false;
    }

    public List<Member> identify(ServerLevel level, BlockEntity be) {
        return isController(be) ? List.of(new Member(be, be, true)) : List.of();
    }

    public Count count(Object handle, ItemMatcher query, Budget budget) {
        var be = (BlockEntity) handle;
        if (!(be.getLevel() instanceof ServerLevel level)) return Count.unavailable("not loaded");
        var handler = StorageAccess.handler(level, be, null);
        for (int i = 0; handler == null && i < Direction.values().length; i++) {
            handler = StorageAccess.handler(level, be, Direction.values()[i]);
        }
        if (handler == null) return Count.unavailable("no item handler");
        return StorageAccess.tally(handler, query, budget);
    }

    private List<BlockPos> members(BlockEntity be) {
        var result = new ArrayList<BlockPos>();
        try {
            Object source = be;
            Method m;
            if (functionalStorage) {
                source = be.getClass().getMethod("getConnectedDrawers").invoke(be);
                m = source.getClass().getMethod("getConnectedDrawers");
            } else {
                m = be.getClass().getMethod("getStoragePositions");
            }
            for (Object o : (List<?>) m.invoke(source)) {
                if (o instanceof Long packed) result.add(BlockPos.of(packed));
                else if (o instanceof BlockPos pos) result.add(pos);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Skipped.one(e);
        }
        return result;
    }

    public Summary summarize(Object handle, Budget budget) {
        var facts = new LinkedHashMap<String, Object>();
        facts.put("block", StorageAccess.block((BlockEntity) handle));
        facts.put("members", members((BlockEntity) handle).size());
        return new Summary(true, facts, null);
    }

    public List<Link> links(Object handle, Budget budget) {
        var be = (BlockEntity) handle;
        var links = new ArrayList<Link>();
        if (!(be.getLevel() instanceof ServerLevel level)) return links;
        for (BlockPos pos : members(be)) {
            if (!budget.take()) break;
            if (StorageAccess.existing(level, pos) != null) {
                links.add(new Link("controller", StorageAccess.position(level, pos), null, true));
            }
        }
        return links;
    }
}
