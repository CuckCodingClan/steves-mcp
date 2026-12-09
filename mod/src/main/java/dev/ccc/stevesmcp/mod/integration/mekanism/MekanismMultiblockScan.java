package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.core.port.mekanism.MekanismData;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mekanism.common.content.boiler.BoilerMultiblockData;
import mekanism.common.content.evaporation.EvaporationMultiblockData;
import mekanism.common.content.matrix.MatrixMultiblockData;
import mekanism.common.content.sps.SPSMultiblockData;
import mekanism.common.content.tank.TankMultiblockData;
import mekanism.common.lib.multiblock.IMultiblock;
import mekanism.common.lib.multiblock.MultiblockData;
import mekanism.common.lib.multiblock.MultiblockManager;
import mekanism.common.lib.multiblock.Structure;
import mekanism.common.tile.prefab.TileEntityStructuralMultiblock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Multiblock data for casings, ports, valves and structural blocks. Induction matrix, dynamic tank, boiler, SPS and
 * thermal evaporation get type specific numbers; any other multiblock (for example from Mekanism Generators) is
 * reported as {@code multiblock} with size and contents only.
 */
final class MekanismMultiblockScan {

    private MekanismMultiblockScan() {
    }

    /** Null when the block entity is no multiblock part. */
    static @Nullable MekanismData.Multiblock read(BlockEntity be) {
        MultiblockData data = data(be);
        if (data == null) {
            return null;
        }
        String type = type(data);
        if (!data.isFormed()) {
            return MekanismData.Multiblock.unformed(type);
        }
        Map<String, Object> d = new LinkedHashMap<>();
        if (data instanceof MatrixMultiblockData m) {
            d.put("transfer_cap_joules", m.getTransferCap());
            d.put("last_input_joules", m.getLastInput());
            d.put("last_output_joules", m.getLastOutput());
            d.put("cells", m.getCellCount());
            d.put("providers", m.getProviderCount());
        } else if (data instanceof TankMultiblockData t) {
            d.put("fluid_capacity_mb", t.getTankCapacity());
            d.put("chemical_capacity_mb", t.getChemicalTankCapacity());
        } else if (data instanceof BoilerMultiblockData b) {
            d.put("last_boil_rate", b.lastBoilRate);
            d.put("last_max_boil_rate", b.lastMaxBoil);
            d.put("superheating_elements", b.superheatingElements);
        } else if (data instanceof SPSMultiblockData s) {
            d.put("process_rate", s.getProcessRate());
            d.put("progress", s.getScaledProgress());
        } else if (data instanceof EvaporationMultiblockData e) {
            d.put("temperature", e.getTemperature());
            d.put("max_fluid_mb", e.getMaxFluid());
        }
        return new MekanismData.Multiblock(type, true, data.length(), data.width(), data.height(),
                data.getVolume(), d);
    }

    /** Adds what the formed structure holds: energy, chemicals and fluids. */
    static void contents(BlockEntity be, List<MekanismData.EnergyContainer> energy,
                         List<MekanismData.ChemicalTank> chemicals, List<MekanismData.FluidTank> fluids) {
        MultiblockData data = data(be);
        if (data == null || !data.isFormed()) {
            return;
        }
        data.getEnergyContainers(null).forEach(c -> energy.add(MekanismBlockScan.energy(c)));
        data.getChemicalTanks(null).forEach(t -> chemicals.add(MekanismChemicalScan.tank(t)));
        data.getFluidTanks(null).forEach(t -> fluids.add(MekanismBlockScan.fluid(t.getFluid(), t.getCapacity())));
    }

    private static @Nullable MultiblockData data(BlockEntity be) {
        if (be instanceof IMultiblock<?> mb) {
            return mb.getMultiblock();
        }
        if (be instanceof TileEntityStructuralMultiblock structural) {
            // A structural block can belong to one structure per manager; report the first formed one.
            for (Map.Entry<MultiblockManager<?>, Structure> e : structural.getStructureMap().entrySet()) {
                MultiblockData data = e.getValue().getMultiblockData();
                if (data != null && data.isFormed()) {
                    return data;
                }
            }
            return structural.getDefaultData();
        }
        return null;
    }

    private static String type(MultiblockData data) {
        if (data instanceof MatrixMultiblockData) {
            return "induction_matrix";
        } else if (data instanceof TankMultiblockData) {
            return "dynamic_tank";
        } else if (data instanceof BoilerMultiblockData) {
            return "boiler";
        } else if (data instanceof SPSMultiblockData) {
            return "sps";
        } else if (data instanceof EvaporationMultiblockData) {
            return "thermal_evaporation_plant";
        }
        return "multiblock";
    }
}
