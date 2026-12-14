package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.waystones.WaystoneTools;
import dev.ccc.stevesmcp.mod.integration.waystones.WaystonesIntegration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.blay09.mods.waystones.api.MutableWaystone;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneStyles;
import net.blay09.mods.waystones.api.WaystonesAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;

/** The Waystones scene. Only reached behind the {@code ModList} check in {@link WaystonesGameTests}. */
final class WaystonesScene {
    private static final BlockPos POS = new BlockPos(1, 2, 1);
    private static final String NAME = "Steve Test\nWaystone";

    private WaystonesScene() {
    }

    private static Map<String, Object> call(GameTestHelper helper, String tool, Map<String, Object> raw) {
        ToolGroup group = new WaystonesIntegration().create(helper.getLevel().getServer());
        var descriptor = group.tools().stream().filter(t -> t.name().equals(tool)).findFirst().orElseThrow();
        return group.call(tool, ToolArgs.of(raw, descriptor));
    }

    @SuppressWarnings("unchecked")
    static void listAndNearest(GameTestHelper helper) {
        BlockPos abs = helper.absolutePos(POS);
        // Placed like world generation does: no player, so no owner and no activation.
        Waystone placed = WaystonesAPI.placeWaystone(helper.getLevel(), abs, WaystoneStyles.DEFAULT)
                .orElseThrow(() -> new GameTestAssertException("placeWaystone returned nothing"));
        if (placed instanceof MutableWaystone mutable) {
            mutable.setName(Component.literal(NAME));
        }
        String dim = helper.getLevel().dimension().location().toString();
        String id = placed.getWaystoneUid().toString();

        Map<String, Object> search = new HashMap<>();
        search.put("search", "steve test");
        search.put("dimension", dim);
        Map<String, Object> listed = call(helper, WaystoneTools.LIST.name(), search);
        List<Map<String, Object>> items = (List<Map<String, Object>>) listed.get("items");
        Map<String, Object> row = items.stream().filter(r -> id.equals(r.get("id"))).findFirst()
                .orElseThrow(() -> new GameTestAssertException("placed waystone not listed: " + listed));
        helper.assertTrue(items.size() == 1, "one waystone for the two block halves: " + items);
        helper.assertTrue("Steve Test Waystone".equals(row.get("name")), "name not cleaned: " + row);
        helper.assertTrue("waystone".equals(row.get("type")), "wrong type: " + row);
        helper.assertTrue(Integer.valueOf(abs.getX()).equals(row.get("x")) && Integer.valueOf(abs.getY()).equals(row.get("y"))
                && Integer.valueOf(abs.getZ()).equals(row.get("z")), "wrong position: " + row);
        helper.assertTrue(Boolean.TRUE.equals(listed.get("untrusted")), "not marked untrusted: " + listed);

        Map<String, Object> at = new HashMap<>();
        at.put("x", abs.getX());
        at.put("y", abs.getY());
        at.put("z", abs.getZ());
        at.put("dimension", dim);
        Map<String, Object> near = call(helper, WaystoneTools.NEAREST.name(), at);
        List<Map<String, Object>> rows = (List<Map<String, Object>>) near.get("waystones");
        helper.assertTrue(!rows.isEmpty() && id.equals(rows.get(0).get("id")), "nearest is not ours: " + near);
        helper.assertTrue(Double.valueOf(0.0).equals(rows.get(0).get("distance")), "distance: " + rows.get(0));
        helper.succeed();
    }
}
