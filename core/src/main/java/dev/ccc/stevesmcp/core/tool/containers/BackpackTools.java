package dev.ccc.stevesmcp.core.tool.containers;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.containers.BackpackReader;
import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** {@code read_backpack}; on only when Sophisticated Backpacks is loaded. */
public final class BackpackTools implements ToolGroup {

    public static final ToolDescriptor READ_BACKPACK = new ToolDescriptor("read_backpack",
            "Contents and upgrades of the Sophisticated Backpacks an online player carries (inventory, armour, "
                    + "offhand, Curios slots). Without slot every backpack found is listed; slot is an inventory "
                    + "slot number. A backpack that was never filled answers opened=false with no stacks. "
                    + "Custom item names appear only with detail=true and are marked untrusted.",
            ToolDescriptor.schema(Schemas.props(
                    "player", Schemas.string(16, "Player name (must be online)."),
                    "slot", Schemas.integer(0, 255, "Inventory slot of the backpack. Default: all backpacks."),
                    "detail", Schemas.bool("Include custom item names. Default false.")), List.of("player")),
            Capability.CONTAINERS);

    private static final int MAX_NAME_LENGTH = 100;

    private final BackpackReader reader;

    public BackpackTools(BackpackReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.CONTAINERS;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(READ_BACKPACK);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        if (!"read_backpack".equals(toolName)) {
            throw new IllegalStateException("no handler for tool " + toolName);
        }
        String player = args.requiredString("player", 16);
        int slotArg = args.optionalInt("slot", -1, -1, 255);
        Integer slot = slotArg < 0 ? null : slotArg;
        boolean detail = args.optionalBoolean("detail", false);
        List<BackpackReader.Backpack> found = reader.find(player, slot, detail);
        if (found.isEmpty()) {
            throw new ToolNotAvailableException(slot == null
                    ? "no backpack found on that player" : "no backpack in that inventory slot");
        }
        boolean untrusted = false;
        List<Map<String, Object>> backpacks = new ArrayList<>();
        for (BackpackReader.Backpack b : found) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("location", b.location());
            m.put("slot", b.slot());
            m.put("item", b.item());
            m.put("opened", b.opened());
            if (b.error() != null) {
                m.put("error", b.error());
            }
            m.put("slots", b.slots());
            List<Map<String, Object>> stacks = new ArrayList<>();
            for (ContainerReader.StackView s : b.stacks()) {
                Map<String, Object> st = new LinkedHashMap<>();
                st.put("slot", s.slot());
                st.putAll(Answers.stack(s.item(), s.count()));
                if (s.slotLimit() > 64) {
                    st.put("slot_limit", s.slotLimit());
                }
                if (s.customName() != null) {
                    st.put("name", UntrustedText.clean(s.customName(), MAX_NAME_LENGTH));
                    untrusted = true;
                }
                stacks.add(st);
            }
            m.put("stacks", stacks);
            m.put("truncated", b.truncated());
            List<Map<String, Object>> upgrades = new ArrayList<>();
            for (BackpackReader.UpgradeView u : b.upgrades()) {
                Map<String, Object> up = new LinkedHashMap<>();
                up.put("slot", u.slot());
                up.put("item", u.item());
                if (u.enabled() != null) {
                    up.put("enabled", u.enabled());
                }
                upgrades.add(up);
            }
            m.put("upgrades", upgrades);
            backpacks.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("player", player);
        out.put("backpacks", backpacks);
        out.put("untrusted", untrusted);
        return out;
    }
}
