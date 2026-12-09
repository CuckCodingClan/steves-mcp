package dev.ccc.stevesmcp.mod.integration.refinedstorage;

import com.refinedmods.refinedstorage.api.autocrafting.status.TaskStatus;
import com.refinedmods.refinedstorage.api.network.Network;
import com.refinedmods.refinedstorage.api.network.autocrafting.AutocraftingNetworkComponent;
import com.refinedmods.refinedstorage.api.network.energy.EnergyNetworkComponent;
import com.refinedmods.refinedstorage.api.network.impl.node.AbstractNetworkNode;
import com.refinedmods.refinedstorage.api.network.impl.node.controller.ControllerNetworkNode;
import com.refinedmods.refinedstorage.api.network.impl.node.storage.StorageNetworkNode;
import com.refinedmods.refinedstorage.api.network.node.GraphNetworkComponent;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.storage.StateTrackedStorage;
import com.refinedmods.refinedstorage.api.storage.Storage;
import com.refinedmods.refinedstorage.api.storage.composite.CompositeStorage;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.api.storage.SerializableStorage;
import com.refinedmods.refinedstorage.common.api.storage.StorageType;
import com.refinedmods.refinedstorage.common.api.support.network.InWorldNetworkNodeContainer;
import com.refinedmods.refinedstorage.common.api.support.network.NetworkNodeContainerProvider;
import com.refinedmods.refinedstorage.common.support.resource.FluidResource;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import com.refinedmods.refinedstorage.neoforge.api.RefinedStorageNeoForgeApi;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.refinedstorage.RsReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Reads Refined Storage 2.0.9 on the server thread. The network is re-resolved from the position on every call
 * (networks are replaced on split and merge, and a block's network is null until the queued initialisation ran).
 * Nothing here inserts, extracts, starts or cancels anything.
 */
public final class RsNetworkReader implements RsReader {

    private final MinecraftServer server;

    public RsNetworkReader(MinecraftServer server) {
        this.server = server;
    }

    private ServerLevel level(BlockPosition pos) {
        ResourceLocation id = ResourceLocation.tryParse(pos.dimension());
        ServerLevel level = id == null ? null
                : server.getLevel(net.minecraft.resources.ResourceKey.create(Registries.DIMENSION, id));
        if (level == null) {
            throw new ToolNotAvailableException("Unknown dimension " + pos.dimension());
        }
        return level;
    }

    @Override
    public boolean isLoaded(BlockPosition pos) {
        return level(pos).hasChunkAt(new BlockPos(pos.x(), pos.y(), pos.z()));
    }

    /** Null when there is no RS block at the position or its node has no network yet. Caller checked loading. */
    public @Nullable Network network(BlockPosition pos) {
        ServerLevel level = level(pos);
        NetworkNodeContainerProvider provider = level.getCapability(
                RefinedStorageNeoForgeApi.INSTANCE.getNetworkNodeContainerProviderCapability(),
                new BlockPos(pos.x(), pos.y(), pos.z()), null);
        if (provider == null) {
            return null;
        }
        for (InWorldNetworkNodeContainer container : provider.getContainers()) {
            Network network = container.getNode().getNetwork();
            if (network != null) {
                return network;
            }
        }
        return null;
    }

    @Override
    public Optional<NetworkInfo> networkInfo(BlockPosition pos) {
        Network network = network(pos);
        if (network == null) {
            return Optional.empty();
        }
        EnergyNetworkComponent energy = network.getComponent(EnergyNetworkComponent.class);
        long stored = energy.getStored();
        long capacity = energy.getCapacity();
        boolean infinite = capacity == Long.MAX_VALUE;
        long usage = 0;
        int controllers = 0;
        int storageNodes = 0;
        Set<InWorldNetworkNodeContainer> containers = network.getComponent(GraphNetworkComponent.class)
                .getContainers(InWorldNetworkNodeContainer.class);
        for (InWorldNetworkNodeContainer c : containers) {
            Object node = c.getNode();
            if (node instanceof ControllerNetworkNode) {
                controllers++;
            }
            if (node instanceof StorageNetworkNode) {
                storageNodes++;
            }
            if (node instanceof AbstractNetworkNode n) {
                usage += n.getEnergyUsage();
            }
        }
        StorageNetworkComponent storage = network.getComponent(StorageNetworkComponent.class);
        AutocraftingNetworkComponent crafting = network.getComponent(AutocraftingNetworkComponent.class);
        return Optional.of(new NetworkInfo(infinite || stored > 0, infinite, stored, capacity, usage, controllers,
                storageNodes, storage.getAll().size(),
                usage(containers, RefinedStorageApi.INSTANCE.getItemStorageType()),
                usage(containers, RefinedStorageApi.INSTANCE.getFluidStorageType()),
                crafting.getPatterns().size(), crafting.getOutputs().size(), crafting.getStatuses().size()));
    }

    private static Usage usage(Set<InWorldNetworkNodeContainer> containers, StorageType type) {
        long used = 0;
        long total = 0;
        boolean unlimited = false;
        for (InWorldNetworkNodeContainer c : containers) {
            if (!(c.getNode() instanceof StorageNetworkNode sn) || !(sn.getStorage() instanceof CompositeStorage cs)) {
                continue;
            }
            for (Storage source : cs.getSources()) {
                if (!(source instanceof StateTrackedStorage st)) {
                    continue;
                }
                if (st.getDelegate() instanceof SerializableStorage ser && ser.getType() != type) {
                    continue;
                }
                used += st.getStored();
                long cap = st.getCapacity();
                if (cap <= 0 || cap == Long.MAX_VALUE) {
                    unlimited = true;
                } else {
                    total += cap;
                }
            }
        }
        return new Usage(used, total, unlimited);
    }

    @Override
    public Optional<List<Stored>> stored(BlockPosition pos) {
        Network network = network(pos);
        if (network == null) {
            return Optional.empty();
        }
        AutocraftingNetworkComponent crafting = network.getComponent(AutocraftingNetworkComponent.class);
        Set<com.refinedmods.refinedstorage.api.resource.ResourceKey> outputs = crafting.getOutputs();
        List<Stored> out = new ArrayList<>();
        for (ResourceAmount ra : network.getComponent(StorageNetworkComponent.class).getAll()) {
            try {
                out.add(stored(ra, outputs));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return Optional.of(out);
    }

    private static Stored stored(ResourceAmount ra,
                                 Set<com.refinedmods.refinedstorage.api.resource.ResourceKey> outputs) {
        com.refinedmods.refinedstorage.api.resource.ResourceKey key = ra.resource();
        String name = null;
        boolean hasComponents = false;
        if (key instanceof ItemResource item) {
            hasComponents = !item.components().isEmpty();
            if (hasComponents) {
                ItemStack stack = item.toItemStack(1);
                if (stack.has(DataComponents.CUSTOM_NAME)) {
                    name = stack.getHoverName().getString();
                }
            }
        } else if (key instanceof FluidResource fluid) {
            hasComponents = !fluid.components().isEmpty();
        }
        return new Stored(kind(key), id(key), ra.amount(), outputs.contains(key), name, hasComponents);
    }

    @Override
    public Optional<List<Craftable>> craftables(BlockPosition pos) {
        Network network = network(pos);
        if (network == null) {
            return Optional.empty();
        }
        AutocraftingNetworkComponent crafting = network.getComponent(AutocraftingNetworkComponent.class);
        List<Craftable> out = new ArrayList<>();
        for (com.refinedmods.refinedstorage.api.resource.ResourceKey key : crafting.getOutputs()) {
            try {
                out.add(new Craftable(kind(key), id(key), crafting.getPatternsByOutput(key).size()));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return Optional.of(out);
    }

    @Override
    public Optional<List<Task>> tasks(BlockPosition pos) {
        Network network = network(pos);
        if (network == null) {
            return Optional.empty();
        }
        List<Task> out = new ArrayList<>();
        for (TaskStatus s : network.getComponent(AutocraftingNetworkComponent.class).getStatuses()) {
            try {
                out.add(task(s));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return Optional.of(out);
    }

    private static Task task(TaskStatus s) {
        int rejected = 0;
        int noneFound = 0;
        int locked = 0;
        for (TaskStatus.Item item : s.items()) {
            switch (item.type()) {
                case REJECTED -> rejected++;
                case NONE_FOUND -> noneFound++;
                case LOCKED -> locked++;
                default -> {
                }
            }
        }
        return new Task(Ids.text(s.info().id().id()), kind(s.info().resource()), id(s.info().resource()),
                s.info().amount(), s.state().name(), s.percentageCompleted(), s.info().startTime(),
                rejected, noneFound, locked);
    }

    private static String kind(com.refinedmods.refinedstorage.api.resource.ResourceKey key) {
        if (key instanceof ItemResource) {
            return KIND_ITEM;
        }
        if (key instanceof FluidResource) {
            return KIND_FLUID;
        }
        return KIND_OTHER;
    }

    private static String id(com.refinedmods.refinedstorage.api.resource.ResourceKey key) {
        if (key instanceof ItemResource item) {
            return Ids.id(BuiltInRegistries.ITEM, item.item());
        }
        if (key instanceof FluidResource fluid) {
            return Ids.id(BuiltInRegistries.FLUID, fluid.fluid());
        }
        return key.toString();
    }
}
