package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.mekanism.MekanismData;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.tile.TileEntityBin;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/** Reads one Mekanism block entity through capabilities (and a few direct getters). Read-only. */
final class MekanismBlockScan {

    /** At most this many non-empty item slots are listed; the slot count is always reported. */
    static final int MAX_SLOTS_LISTED = 100;

    private MekanismBlockScan() {
    }

    static MekanismData.Block read(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof TileEntityMekanism mek)) {
            throw new ToolNotAvailableException("not a Mekanism block: "
                    + Ids.id(BuiltInRegistries.BLOCK, state.getBlock()));
        }
        String blockId = Ids.id(BuiltInRegistries.BLOCK, state.getBlock());

        MekanismData.Multiblock multiblock = MekanismMultiblockScan.read(be);
        List<MekanismData.EnergyContainer> energy = new ArrayList<>();
        List<MekanismData.ChemicalTank> chemicals = new ArrayList<>();
        List<MekanismData.FluidTank> fluids = new ArrayList<>();
        List<MekanismData.ItemSlot> items = new ArrayList<>();
        int itemSlots = 0;
        if (multiblock != null && multiblock.formed()) {
            // Casings expose no capabilities; the structure data holds the contents.
            MekanismMultiblockScan.contents(be, energy, chemicals, fluids);
        } else {
            readEnergy(level, pos, state, be, energy);
            MekanismChemicalScan.read(level, pos, state, be, chemicals);
            readFluids(level, pos, state, be, fluids);
            IItemHandler handler = firstCap(level, Capabilities.ItemHandler.BLOCK, pos, state, be);
            if (handler != null) {
                itemSlots = handler.getSlots();
                for (int i = 0; i < itemSlots && items.size() < MAX_SLOTS_LISTED; i++) {
                    try {
                        ItemStack stack = handler.getStackInSlot(i);
                        if (!stack.isEmpty()) {
                            items.add(new MekanismData.ItemSlot(i, Ids.id(BuiltInRegistries.ITEM, stack.getItem()),
                                    stack.getCount(), handler.getSlotLimit(i), customName(stack)));
                        }
                    } catch (RuntimeException | LinkageError e) {
                        Skipped.one(e);
                    }
                }
            }
        }

        MekanismData.Bin bin = null;
        if (be instanceof TileEntityBin b) {
            var slot = b.getBinSlot();
            String locked = slot.isLocked() ? Ids.id(BuiltInRegistries.ITEM, slot.getLockStack().getItem()) : null;
            bin = new MekanismData.Bin(slot.isLocked(), locked, b.getTier().getStorage());
        }
        MekanismData.Progress progress = null;
        if (be instanceof TileEntityProgressMachine<?> p) {
            progress = new MekanismData.Progress(p.getOperatingTicks(), p.getTicksRequired());
        }
        String redstone = mek.supportsRedstone() ? mek.getControlType().name().toLowerCase(Locale.ROOT) : null;
        return new MekanismData.Block(true, blockId, mek.getActive(), redstone, energy, chemicals, fluids,
                itemSlots, items, progress, bin, multiblock);
    }

    private static void readEnergy(ServerLevel level, BlockPos pos, BlockState state, BlockEntity be,
                                   List<MekanismData.EnergyContainer> out) {
        IStrictEnergyHandler h = firstCap(level, mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(),
                pos, state, be);
        if (h == null) {
            return;
        }
        for (int i = 0; i < h.getEnergyContainerCount(); i++) {
            out.add(energy(h.getEnergy(i), h.getMaxEnergy(i)));
        }
    }

    static MekanismData.EnergyContainer energy(long joules, long maxJoules) {
        // Mekanism's own conversion (config forgeConversionRate); the long overload clamps.
        return new MekanismData.EnergyContainer(joules, maxJoules,
                EnergyUnit.FORGE_ENERGY.convertTo(joules), EnergyUnit.FORGE_ENERGY.convertTo(maxJoules));
    }

    static MekanismData.EnergyContainer energy(IEnergyContainer c) {
        return energy(c.getEnergy(), c.getMaxEnergy());
    }

    private static void readFluids(ServerLevel level, BlockPos pos, BlockState state, BlockEntity be,
                                   List<MekanismData.FluidTank> out) {
        IFluidHandler h = firstCap(level, Capabilities.FluidHandler.BLOCK, pos, state, be);
        if (h == null) {
            return;
        }
        for (int i = 0; i < h.getTanks(); i++) {
            try {
                out.add(fluid(h.getFluidInTank(i), h.getTankCapacity(i)));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
    }

    static MekanismData.FluidTank fluid(FluidStack stack, long capacity) {
        return new MekanismData.FluidTank(stack.isEmpty() ? null
                : Ids.id(BuiltInRegistries.FLUID, stack.getFluid()), stack.getAmount(), capacity);
    }

    /** The capability from the null side, else from the first side that has one (sided machines). */
    static <T> @Nullable T firstCap(ServerLevel level, BlockCapability<T, @Nullable Direction> cap, BlockPos pos,
                                    BlockState state, BlockEntity be) {
        T found = level.getCapability(cap, pos, state, be, null);
        if (found != null) {
            return found;
        }
        for (Direction d : Direction.values()) {
            found = level.getCapability(cap, pos, state, be, d);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    static @Nullable String customName(ItemStack stack) {
        var name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? null : name.getString();
    }
}
