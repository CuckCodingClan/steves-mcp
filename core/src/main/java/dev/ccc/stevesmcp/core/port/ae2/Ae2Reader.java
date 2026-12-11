package dev.ccc.stevesmcp.core.port.ae2;

import dev.ccc.stevesmcp.core.tool.BlockPosition;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * What the AE2 tools need from a network. A network is addressed by the position of any of its blocks. Every
 * method except {@link #isLoaded} throws {@code ToolNotAvailableException} when there is no network at the
 * position (unknown dimension, not an AE2 block, empty grid). The methods that read storage, patterns or CPUs also
 * throw it when the network has no power or is still booting; {@link #networkInfo} reports those states instead.
 * No Minecraft types here.
 */
public interface Ae2Reader {

    /** Kinds of keys. Items and fluids are exact; chemicals and everything else are matched by key type id. */
    String KIND_ITEM = "item";
    String KIND_FLUID = "fluid";
    String KIND_CHEMICAL = "chemical";
    String KIND_OTHER = "other";

    /** False when the chunk of the position is not loaded; the tools then answer {@code loaded: false}. */
    boolean isLoaded(BlockPosition pos);

    NetworkInfo networkInfo(BlockPosition pos);

    /** Lazy server-thread traversal, in no particular order. */
    Iterable<StoredKey> storedKeys(BlockPosition pos);

    /** Stored amount of every key with this id and kind, summed over variants (different components). */
    KeyInfo keyInfo(BlockPosition pos, String kind, String id);

    /** Lazy traversal of pattern outputs, in no particular order. */
    Iterable<CraftableKey> craftables(BlockPosition pos);

    CraftingOverview crafting(BlockPosition pos);

    /**
     * One stored key. {@code amount} is in the unit AE2 stores: item count, fluid in mB, other types raw.
     */
    record StoredKey(String kind, String keyType, String id, long amount, boolean hasComponents,
                     Supplier<String> displayName, BooleanSupplier craftable, int variant) {
        public StoredKey(String kind, String keyType, String id, long amount, boolean hasComponents,
                         Supplier<String> displayName, BooleanSupplier craftable) {
            this(kind, keyType, id, amount, hasComponents, displayName, craftable, 0);
        }
    }

    record CraftableKey(String kind, String keyType, String id, Supplier<String> displayName,
                        IntSupplier patternCount, int variant) {
        public CraftableKey(String kind, String keyType, String id, Supplier<String> displayName,
                            IntSupplier patternCount) {
            this(kind, keyType, id, displayName, patternCount, 0);
        }
    }

    record KeyInfo(String kind, String id, long amount, int variants, boolean craftable, int patternCount,
                   String displayName, boolean hasComponents) {
    }

    /**
     * Bytes of the cells of one key group. {@code usedBytes} is null when AE2 internals could not be read, or when
     * the cells are not basic cells; {@code unmeasuredCells} counts the cells without byte numbers.
     */
    record ByteTotals(int cells, long totalBytes, Long usedBytes, int unmeasuredCells) {
    }

    record NetworkInfo(boolean online, boolean powered, boolean booting, String controllerState,
                       String channelMode, int channelsUsed,
                       double storedPowerAe, double maxStoredPowerAe, double storedPowerFe, double maxStoredPowerFe,
                       double idleUsageAePerTick, double averageUsageAePerTick, double averageInjectionAePerTick,
                       int drives, int cells, int storedKeyTypes,
                       ByteTotals itemBytes, ByteTotals fluidBytes, ByteTotals otherBytes) {
    }

    record CraftingOverview(List<Cpu> cpus) {
        public CraftingOverview {
            cpus = List.copyOf(cpus);
        }
    }

    /** {@code name} is player-written (null when the CPU is unnamed). */
    record Cpu(String name, boolean busy, long storageBytes, int coProcessors, String selectionMode,
               Job job) {
    }

    record Job(String kind, String keyType, String id, Supplier<String> displayName, long amount,
               long totalItems, long progress, long elapsedNanos) {
    }
}
