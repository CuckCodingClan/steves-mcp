package dev.ccc.stevesmcp.mod.integration.refinedstorage;

import com.refinedmods.refinedstorage.api.network.Network;
import com.refinedmods.refinedstorage.api.network.energy.EnergyNetworkComponent;
import com.refinedmods.refinedstorage.api.network.impl.node.externalstorage.ExternalStorageNetworkNode;
import com.refinedmods.refinedstorage.api.network.node.GraphNetworkComponent;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.common.api.storage.root.FuzzyRootStorage;
import com.refinedmods.refinedstorage.common.api.support.network.InWorldNetworkNodeContainer;
import com.refinedmods.refinedstorage.common.storage.externalstorage.AbstractExternalStorageBlockEntity;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.mod.storage.Budget;
import dev.ccc.stevesmcp.mod.storage.ItemMatcher;
import dev.ccc.stevesmcp.mod.storage.StorageAccess;
import dev.ccc.stevesmcp.mod.storage.StorageProbe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Refined Storage 2 networks as storage systems. Only reached through StorageProbes after the mod check. */
public final class RsStorageProbe implements StorageProbe {
    private final MinecraftServer server;

    public RsStorageProbe(MinecraftServer server) { this.server = server; }

    public String kind() { return "rs"; }

    public List<Member> identify(ServerLevel level, BlockEntity be) {
        var members = new ArrayList<Member>(1);
        for (Network network : RsNetworkReader.networksOf(level, be)) members.add(new Member(network, network, false));
        return members;
    }

    private static boolean online(Network network) {
        var energy = network.getComponent(EnergyNetworkComponent.class);
        return energy.getCapacity() == Long.MAX_VALUE || energy.getStored() > 0;
    }

    public Count count(Object handle, ItemMatcher query, Budget budget) {
        Network network = (Network) handle;
        if (!online(network)) return Count.unavailable("not powered");
        StorageNetworkComponent storage = network.getComponent(StorageNetworkComponent.class);
        long amount = 0;
        int variants = 0;
        if (storage instanceof FuzzyRootStorage fuzzy) {
            for (var item : query.items()) {
                // Never getAll(): it copies the whole network.
                for (var key : fuzzy.getFuzzy(new ItemResource(item, DataComponentPatch.EMPTY))) {
                    if (!budget.take()) return new Count(amount, variants, true, null);
                    long n = storage.get(key);
                    if (n > 0) { amount += n; variants++; }
                }
            }
            return new Count(amount, variants, false, null);
        }
        var it = RsResourceView.entries(storage).iterator();
        while (it.hasNext()) {
            if (!budget.take()) return new Count(amount, variants, true, null);
            var entry = it.next();
            if (entry.resource() instanceof ItemResource r && query.matches(r.item())) {
                amount += entry.amount();
                variants++;
            }
        }
        return new Count(amount, variants, false, null);
    }

    public Summary summarize(Object handle, Budget budget) {
        Network network = (Network) handle;
        var energy = network.getComponent(EnergyNetworkComponent.class);
        var facts = new LinkedHashMap<String, Object>();
        facts.put("energy_infinite", energy.getCapacity() == Long.MAX_VALUE);
        return new Summary(online(network), facts, null);
    }

    /** Facing of an external storage block from its direction/facing block state property, or null. */
    private static Direction facing(BlockState state) {
        for (var property : state.getProperties()) {
            if (property.getName().equals("direction") || property.getName().equals("facing")) {
                Object value = state.getValue(property);
                if (value instanceof Direction d) return d;
            }
        }
        return null;
    }

    private static void towards(ServerLevel level, BlockPos from, BlockState state, List<Link> out) {
        Direction facing = facing(state);
        if (facing != null) {
            out.add(new Link("external_storage", StorageAccess.position(level, from.relative(facing)), null, true));
            return;
        }
        var candidates = new ArrayList<BlockPos>();
        for (Direction d : Direction.values()) {
            BlockPos p = from.relative(d);
            var be = StorageAccess.existing(level, p);
            if (be != null && StorageAccess.handler(level, be, d.getOpposite()) != null) candidates.add(p);
        }
        for (BlockPos p : candidates) {
            out.add(new Link("external_storage", StorageAccess.position(level, p), null, candidates.size() == 1));
        }
    }

    public List<Link> links(Object handle, Budget budget) {
        Network network = (Network) handle;
        var links = new ArrayList<Link>();
        for (InWorldNetworkNodeContainer c : network.getComponent(GraphNetworkComponent.class)
                .getContainers(InWorldNetworkNodeContainer.class)) {
            if (!budget.take()) { budget.truncate("links"); break; }
            try {
                if (!(c.getNode() instanceof ExternalStorageNetworkNode)) continue;
                var global = c.getPosition();
                ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, global.dimension().location()));
                if (level == null) continue;
                BlockPos pos = global.pos();
                var be = StorageAccess.existing(level, pos);
                if (be != null) towards(level, pos, be.getBlockState(), links);
            } catch (RuntimeException | LinkageError e) { Skipped.one(e); }
        }
        return links;
    }

    public List<Link> reverseLinks(ServerLevel level, BlockPos container, Budget budget) {
        var links = new ArrayList<Link>();
        for (Direction d : Direction.values()) {
            if (!budget.take()) break;
            BlockEntity neighbour = StorageAccess.existing(level, container.relative(d));
            if (!(neighbour instanceof AbstractExternalStorageBlockEntity)) continue;
            Direction facing = facing(neighbour.getBlockState());
            if (facing != null && facing != d.getOpposite()) continue;
            for (Network network : RsNetworkReader.networksOf(level, neighbour)) {
                links.add(new Link("external_storage", null, network, facing != null));
            }
        }
        return links;
    }
}
