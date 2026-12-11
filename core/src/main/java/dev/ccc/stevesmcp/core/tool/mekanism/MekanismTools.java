package dev.ccc.stevesmcp.core.tool.mekanism;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.mekanism.MekanismData;
import dev.ccc.stevesmcp.core.port.mekanism.MekanismReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ae2.StoragePage;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** {@code mek_read_block}, {@code mek_qio_info}, {@code mek_qio_items}. */
public final class MekanismTools implements ToolGroup {

    public static final ToolDescriptor READ_BLOCK = new ToolDescriptor("mek_read_block",
            "Reads a Mekanism block: energy (Joules and FE), fluids and chemicals (mB), slots (bins: real "
                    + "counts), machine progress (ticks) and redstone mode. For multiblocks give any casing, "
                    + "port or valve position. Use get_block if unsure what is there.",
            ToolDescriptor.schema(Schemas.position(), Schemas.POSITION_REQUIRED), Capability.MEKANISM);

    public static final ToolDescriptor QIO_INFO = new ToolDescriptor("mek_qio_info",
            "Capacity of a Mekanism QIO frequency: item counts and types used/total, and its drives. "
                    + "Give any QIO member position (drive array, dashboard, importer, exporter). "
                    + "For contents use mek_qio_items.",
            ToolDescriptor.schema(Schemas.position(), Schemas.POSITION_REQUIRED), Capability.MEKANISM);

    public static final ToolDescriptor QIO_ITEMS = new ToolDescriptor("mek_qio_items",
            "What a Mekanism QIO system stores (items only), paged: item id and count. Filter with search "
                    + "(text in the id) and sort by count or id. Give any QIO block position on the frequency. "
                    + "For capacity use mek_qio_info.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props("search", Schemas.string(64, "Text in the item id, e.g. iron_ingot."),
                            "sort", Schemas.enumOf(List.of("count", "name"), "Count descending or id order.")),
                    StoragePage.schema()), Schemas.POSITION_REQUIRED), Capability.MEKANISM);

    static final int NAME_LENGTH = 100;
    static final int MAX_DRIVES = 100;

    private final MekanismReader reader;

    public MekanismTools(MekanismReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.MEKANISM;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(READ_BLOCK, QIO_INFO, QIO_ITEMS);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "mek_read_block" -> readBlock(args.position());
            case "mek_qio_info" -> qioInfo(args.position());
            case "mek_qio_items" -> qioItems(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> readBlock(BlockPosition pos) {
        MekanismData.Block b = reader.readBlock(pos);
        if (!b.loaded()) {
            return Answers.notLoaded(pos);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("loaded", true);
        out.put("block", b.blockId());
        if (b.active() != null) {
            out.put("active", b.active());
        }
        if (b.redstoneMode() != null) {
            out.put("redstone_mode", b.redstoneMode());
        }
        boolean untrusted = false;
        if (!b.energy().isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (MekanismData.EnergyContainer e : b.energy()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("stored_joules", e.stored());
                m.put("capacity_joules", e.capacity());
                m.put("stored_fe", e.storedFe());
                m.put("capacity_fe", e.capacityFe());
                list.add(m);
            }
            out.put("energy", list);
        }
        if (!b.chemicals().isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (MekanismData.ChemicalTank t : b.chemicals()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("chemical", t.chemical());
                m.put("amount_mb", t.amount());
                m.put("capacity_mb", t.capacity());
                list.add(m);
            }
            out.put("chemical_tanks", list);
        }
        if (!b.fluids().isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (MekanismData.FluidTank t : b.fluids()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("fluid", t.fluid());
                m.put("amount_mb", t.amount());
                m.put("capacity_mb", t.capacity());
                list.add(m);
            }
            out.put("fluid_tanks", list);
        }
        if (b.itemSlots() > 0) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (MekanismData.ItemSlot s : b.items()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("slot", s.slot());
                m.putAll(Answers.stack(s.item(), s.count()));
                m.put("slot_limit", s.limit());
                if (s.customName() != null) {
                    m.put("name", UntrustedText.clean(s.customName(), NAME_LENGTH));
                    untrusted = true;
                }
                list.add(m);
            }
            out.put("item_slots", b.itemSlots());
            out.put("items", list);
        }
        if (b.bin() != null) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("locked", b.bin().locked());
            if (b.bin().lockedItem() != null) {
                m.put("locked_item", b.bin().lockedItem());
            }
            m.put("capacity", b.bin().capacity());
            out.put("bin", m);
        }
        if (b.progress() != null) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("operating_ticks", b.progress().operatingTicks());
            m.put("ticks_required", b.progress().ticksRequired());
            out.put("progress", m);
        }
        if (b.multiblock() != null) {
            MekanismData.Multiblock mb = b.multiblock();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", mb.type());
            m.put("formed", mb.formed());
            if (mb.formed()) {
                m.put("length", mb.length());
                m.put("width", mb.width());
                m.put("height", mb.height());
                m.put("volume", mb.volume());
                m.putAll(mb.details());
            }
            out.put("multiblock", m);
        }
        out.put("untrusted", untrusted);
        return out;
    }

    private Map<String, Object> qioInfo(BlockPosition pos) {
        MekanismData.QioInfo info = reader.qioInfo(pos);
        if (!info.loaded()) {
            return Answers.notLoaded(pos);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("loaded", true);
        out.put("frequency", UntrustedText.clean(info.frequency(), NAME_LENGTH));
        out.put("items_used", info.itemsUsed());
        out.put("items_total", info.itemsTotal());
        out.put("types_used", info.typesUsed());
        out.put("types_total", info.typesTotal());
        List<Map<String, Object>> drives = new ArrayList<>();
        for (MekanismData.QioDrive d : info.drives()) {
            if (drives.size() >= MAX_DRIVES) {
                break;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("drive", d.driveItem());
            m.put("x", d.x());
            m.put("y", d.y());
            m.put("z", d.z());
            m.put("slot", d.slot());
            m.put("items_used", d.itemsUsed());
            m.put("items_total", d.itemsTotal());
            m.put("types_used", d.typesUsed());
            m.put("types_total", d.typesTotal());
            drives.add(m);
        }
        out.put("drive_count", info.drives().size());
        out.put("drives", drives);
        out.put("drives_truncated", info.drives().size() > drives.size());
        out.put("untrusted", true);
        return out;
    }

    private Map<String, Object> qioItems(ToolArgs args) {
        BlockPosition pos = args.position();
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        String sort = args.optionalString("sort", "count", 16);
        if (!List.of("count", "name").contains(sort)) throw new ToolArgException("sort must be count or name");
        var byId = Comparator.comparing(MekanismData.QioStack::item);
        var byCount = Comparator.comparingLong(MekanismData.QioStack::count).reversed();
        var selection = new StoragePage<>(StoragePage.paging(args),
                (sort.equals("name") ? byId.thenComparing(byCount) : byCount.thenComparing(byId))
                        .thenComparingInt(MekanismData.QioStack::variant));
        MekanismData.QioItems qio = reader.qioItems(pos);
        if (!qio.loaded()) return Answers.notLoaded(pos);
        for (MekanismData.QioStack s : qio.stacks()) {
            if (!selection.visit()) break;
            if (s != null && s.item().contains(search)) selection.add(s);
        }
        Page<MekanismData.QioStack> page = selection.page();
        List<Map<String, Object>> items = new ArrayList<>();
        for (MekanismData.QioStack s : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>(Answers.stack(s.item(), s.count()));
            m.put("kind", "item");
            if (s.customName() != null) {
                m.put("name", UntrustedText.clean(s.customName(), NAME_LENGTH));
            }
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("frequency", UntrustedText.clean(qio.frequency(), NAME_LENGTH));
        out.putAll(selection.answer(items, page, true));
        // The frequency name is player-written, so every answer is untrusted whether or not an item has a name.
        out.put("untrusted", true);
        return out;
    }
}
