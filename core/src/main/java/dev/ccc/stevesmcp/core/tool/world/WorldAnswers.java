package dev.ccc.stevesmcp.core.tool.world;

import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Maps reader records to answer maps. */
final class WorldAnswers {

    static final int MAX_NAME = 100;

    private WorldAnswers() {
    }

    /** {@code item, count, kind}, plus a cleaned custom name and component summary when present. */
    static Map<String, Object> stack(WorldReader.StackInfo s) {
        Map<String, Object> out = Answers.stack(s.item(), s.count());
        out.put("kind", "item");
        if (s.name() != null && !s.name().isBlank()) {
            out.put("name", UntrustedText.clean(s.name(), MAX_NAME));
        }
        if (s.components() != null && !s.components().isEmpty()) {
            out.put("components", s.components());
        }
        return out;
    }

    static Map<String, Object> slot(WorldReader.Slot slot) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("slot", slot.slot());
        if (slot.label() != null) {
            out.put("label", slot.label());
        }
        out.putAll(stack(slot.stack()));
        return out;
    }

    static List<Map<String, Object>> slots(List<WorldReader.Slot> slots) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (WorldReader.Slot slot : slots) {
            out.add(slot(slot));
        }
        return out;
    }

    /** Curios slots: {@code slot_type, index}, then the stack. */
    static List<Map<String, Object>> curios(List<WorldReader.Slot> slots) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (WorldReader.Slot slot : slots) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slot_type", slot.label());
            m.put("index", slot.slot());
            m.putAll(stack(slot.stack()));
            out.add(m);
        }
        return out;
    }

    static boolean anyUntrusted(List<List<WorldReader.Slot>> lists) {
        for (List<WorldReader.Slot> list : lists) {
            for (WorldReader.Slot s : list) {
                if (s.stack().name() != null && !s.stack().name().isBlank()) {
                    return true;
                }
            }
        }
        return false;
    }

    static Map<String, Object> playerSummary(WorldReader.PlayerSummary p) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", UntrustedText.clean(p.name(), MAX_NAME));
        out.put("uuid", p.uuid());
        out.put("dimension", p.dimension());
        out.put("x", round(p.x()));
        out.put("y", round(p.y()));
        out.put("z", round(p.z()));
        out.put("game_mode", p.gameMode());
        out.put("health", round(p.health()));
        out.put("food", p.food());
        return out;
    }

    static Map<String, Object> playerDetail(WorldReader.PlayerDetail d) {
        Map<String, Object> out = playerSummary(d.summary());
        out.put("untrusted", true);
        out.put("xp_level", d.xpLevel());
        List<Map<String, Object>> effects = new ArrayList<>();
        for (WorldReader.Effect e : d.effects()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("effect", e.id());
            m.put("amplifier", e.amplifier());
            m.put("duration_ticks", e.durationTicks());
            effects.add(m);
        }
        out.put("effects", effects);
        if (d.spawn() == null) {
            out.put("spawn", null);
        } else {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("dimension", d.spawn().dimension());
            s.put("x", d.spawn().x());
            s.put("y", d.spawn().y());
            s.put("z", d.spawn().z());
            out.put("spawn", s);
        }
        return out;
    }

    static Map<String, Object> offlinePlayer(WorldReader.OfflinePlayer p) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("uuid", p.uuid());
        out.put("dimension", p.dimension());
        out.put("x", round(p.x()));
        out.put("y", round(p.y()));
        out.put("z", round(p.z()));
        out.put("last_seen", p.lastSeen());
        out.put("health", p.health() == null ? null : round(p.health()));
        out.put("xp_level", p.xpLevel());
        var top = p.inventory().stream().sorted(java.util.Comparator
                .comparingLong((WorldReader.Slot s) -> s.stack().count()).reversed()
                .thenComparing(s -> s.stack().item()).thenComparingInt(WorldReader.Slot::slot)).limit(20).toList();
        out.put("inventory", slots(top));
        out.put("inventory_total", p.inventory().size());
        if (p.inventory().size() > top.size()) {
            out.put("inventory_truncated", true);
        }
        out.put("ender_chest_count", p.enderChestCount());
        out.put("untrusted", anyUntrusted(List.of(top)));
        return out;
    }

    static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
