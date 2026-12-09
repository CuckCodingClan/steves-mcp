package dev.ccc.stevesmcp.core.port.mekanism;

import java.util.List;
import java.util.Map;

/** Result records of {@link MekanismReader}. No Minecraft types; strings are registry ids or plain text. */
public final class MekanismData {

    private MekanismData() {
    }

    /** One energy container; Joules as Mekanism stores them, FE through Mekanism's configured conversion. */
    public record EnergyContainer(long stored, long capacity, long storedFe, long capacityFe) {
    }

    /** One chemical tank; {@code chemical} is null when empty. Amounts are mB. */
    public record ChemicalTank(String chemical, long amount, long capacity) {
    }

    /** One fluid tank; {@code fluid} is null when empty. Amounts are mB. */
    public record FluidTank(String fluid, long amount, long capacity) {
    }

    /** A non-empty item slot. {@code customName} is player-written and may be null. */
    public record ItemSlot(int slot, String item, long count, long limit, String customName) {
    }

    public record Progress(int operatingTicks, int ticksRequired) {
    }

    public record Bin(boolean locked, String lockedItem, long capacity) {
    }

    /**
     * Multiblock structure data. {@code type} is for example {@code induction_matrix}; {@code details} are
     * type specific values with plain JSON types (numbers, strings, booleans).
     */
    public record Multiblock(String type, boolean formed, int length, int width, int height, int volume,
                             Map<String, Object> details) {
        public Multiblock {
            details = Map.copyOf(details);
        }

        public static Multiblock unformed(String type) {
            return new Multiblock(type, false, 0, 0, 0, 0, Map.of());
        }
    }

    /** Everything {@code mek_read_block} reports. Sections that do not apply are empty or null. */
    public record Block(boolean loaded, String blockId, Boolean active, String redstoneMode,
                        List<EnergyContainer> energy, List<ChemicalTank> chemicals, List<FluidTank> fluids,
                        int itemSlots, List<ItemSlot> items, Progress progress, Bin bin,
                        Multiblock multiblock) {
        public Block {
            energy = List.copyOf(energy);
            chemicals = List.copyOf(chemicals);
            fluids = List.copyOf(fluids);
            items = List.copyOf(items);
        }

        public static Block notLoaded() {
            return new Block(false, "", null, null, List.of(), List.of(), List.of(), 0, List.of(), null, null, null);
        }
    }

    /** A drive in a QIO frequency; position is of the drive array holding it. */
    public record QioDrive(String driveItem, int x, int y, int z, int slot, long itemsUsed, long itemsTotal,
                           int typesUsed, int typesTotal) {
    }

    /** {@code frequency} is the player-written frequency name. */
    public record QioInfo(boolean loaded, String frequency, long itemsUsed, long itemsTotal, int typesUsed,
                          int typesTotal, List<QioDrive> drives) {
        public QioInfo {
            drives = List.copyOf(drives);
        }

        public static QioInfo notLoaded() {
            return new QioInfo(false, "", 0, 0, 0, 0, List.of());
        }
    }

    /** One stored item type (the same item id can appear several times with different components). */
    public record QioStack(String item, long count, String customName, int variant) {
        public QioStack(String item, long count, String customName) {
            this(item, count, customName, 0);
        }
    }

    public record QioItems(boolean loaded, String frequency, Iterable<QioStack> stacks) {

        public static QioItems notLoaded() {
            return new QioItems(false, "", List.of());
        }
    }
}
