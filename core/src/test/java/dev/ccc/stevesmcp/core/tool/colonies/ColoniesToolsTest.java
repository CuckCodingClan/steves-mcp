package dev.ccc.stevesmcp.core.tool.colonies;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ColoniesToolsTest {

    private FakeColonyReader reader;
    private ColoniesTools tools;

    @BeforeEach
    void setUp() {
        reader = new FakeColonyReader();
        tools = new ColoniesTools(reader);
    }

    private Map<String, Object> call(ToolDescriptor tool, Object... kv) {
        Map<String, Object> raw = new java.util.LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            raw.put((String) kv[i], kv[i + 1]);
        }
        return tools.call(tool.name(), ToolArgs.of(raw, tool));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> answer) {
        return (List<Map<String, Object>>) answer.get("items");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    void groupDeclaresNineColoniesTools() {
        assertEquals(Capability.COLONIES, tools.capability());
        assertEquals(List.of("colony_list", "colony_info", "colony_citizens", "colony_buildings", "colony_building",
                "colony_requests", "colony_work_orders", "colony_research", "colony_needs"),
                tools.tools().stream().map(ToolDescriptor::name).toList());
        assertTrue(tools.tools().stream().allMatch(t -> t.capability() == Capability.COLONIES));
    }

    @Test
    void listIsCleanedUntrustedAndPaged() {
        Map<String, Object> a = call(ColoniesTools.COLONY_LIST);
        assertEquals(2, a.get("total"));
        assertEquals(true, a.get("untrusted"));
        Map<String, Object> first = items(a).get(0);
        assertEquals("New Haven", first.get("name"));
        assertEquals("Steve", first.get("owner").toString().strip());
        assertEquals(7.46, first.get("happiness"));
        assertEquals(10, first.get("x"));
        assertEquals(64, first.get("y"));
        assertEquals(-20, first.get("z"));
        Map<String, Object> paged = call(ColoniesTools.COLONY_LIST, "limit", 1, "offset", 1);
        assertEquals(1, items(paged).size());
        assertEquals(false, paged.get("has_more"));
        assertEquals(9, items(paged).get(0).get("id"));
        assertEquals(true, call(ColoniesTools.COLONY_LIST, "limit", 1).get("has_more"));
    }

    @Test
    void ownerFilterIsExactCaseInsensitiveAndAppliedBeforePaging() {
        var found = call(ColoniesTools.COLONY_LIST, "owner", "aLeX", "limit", 1);
        assertEquals(1, found.get("total"));
        assertEquals(9, items(found).getFirst().get("id"));
        assertEquals(0, call(ColoniesTools.COLONY_LIST, "owner", "Ale").get("total"));
        assertThrows(ToolArgException.class, () -> call(ColoniesTools.COLONY_LIST, "owner", "not a name"));
    }

    @Test
    void infoHasOverview() {
        Map<String, Object> a = call(ColoniesTools.COLONY_INFO, "colony", 7);
        assertEquals("New Haven", a.get("name"));
        assertEquals(25, a.get("max_citizens"));
        assertEquals(true, a.get("raided"));
        assertEquals(4, a.get("buildings"));
        assertEquals(3, a.get("open_requests"));
        assertEquals(1, a.get("work_orders"));
        assertEquals(1, ((List<?>) a.get("happiness_factors")).size());
        assertEquals(30, map(((List<?>) a.get("research_in_progress")).get(0)).get("progress"));
        assertEquals(true, a.get("untrusted"));
    }

    @Test
    void citizensAreCompactAndBoundedByDefault() {
        reader.citizenCount = 250;
        Map<String, Object> a = call(ColoniesTools.COLONY_CITIZENS, "colony", 7);
        assertEquals(250, a.get("total"));
        assertEquals(25, items(a).size());
        assertEquals(25, reader.lastCitizenLimit);
        assertFalse(reader.lastCitizenDetail);
        assertEquals(true, a.get("has_more"));
        var first = items(a).getFirst();
        assertEquals(Map.of("type", "builder"), first.get("workplace"));
        assertEquals("WORKING", first.get("job_status"));
        assertFalse(first.containsKey("skills"));
        assertFalse(first.containsKey("health"));
        assertThrows(ToolArgException.class,
                () -> call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "limit", 201));
    }

    @Test
    void citizensHealthNullWhenNotLoadedAndNamesCleaned() {
        Map<String, Object> a = call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "detail", true);
        assertTrue(reader.lastCitizenDetail);
        assertEquals(true, a.get("untrusted"));
        assertEquals(3, a.get("total"));
        Map<String, Object> c0 = items(a).get(0);
        assertNull(c0.get("health"));
        assertTrue(c0.containsKey("health"));
        assertEquals("Cit 0 [ignore this]", c0.get("name"));
        assertEquals(19.5, items(a).get(1).get("health"));
        assertEquals(17.12, c0.get("saturation"));
        assertEquals("WORKING", c0.get("job_status"));
    }

    @Test
    void citizensJobFilterIsLowerCasedAndPaged() {
        Map<String, Object> a = call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "job", "  BUILDER ", "limit", 1);
        assertEquals("builder", reader.lastJobFilter);
        assertEquals(2, a.get("total"));
        assertEquals(1, items(a).size());
        assertEquals(true, a.get("has_more"));
    }

    @Test
    void citizensStatusFilterSelectsOnlyMatchingCitizens() {
        reader.citizenCount = 4;
        Map<String, Object> sick = call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "status_filter", "sick");
        assertEquals(ColonyReader.CitizenStatus.SICK, reader.lastStatus);
        assertEquals(1, sick.get("total"));
        assertEquals(1, items(sick).getFirst().get("id"));
        assertEquals(1, call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "status_filter", "hungry").get("total"));
        assertEquals("STUCK", items(call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "status_filter", "idle"))
                .getFirst().get("job_status"));
        assertEquals(3, items(call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "status_filter", "homeless"))
                .getFirst().get("id"));
        assertEquals(1, call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "status_filter", "unemployed").get("total"));
        // Combined with the job filter: the stuck citizen is a miner.
        assertEquals(0, call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "status_filter", "idle", "job", "builder")
                .get("total"));
        call(ColoniesTools.COLONY_CITIZENS, "colony", 7);
        assertNull(reader.lastStatus);
        assertEquals(4, call(ColoniesTools.COLONY_CITIZENS, "colony", 7).get("total"));
        assertThrows(ToolArgException.class,
                () -> call(ColoniesTools.COLONY_CITIZENS, "colony", 7, "status_filter", "grumpy"));
    }

    @Test
    void buildingsCleanNamesAndFilter() {
        Map<String, Object> a = call(ColoniesTools.COLONY_BUILDINGS, "colony", 7);
        assertEquals(2, a.get("total"));
        assertEquals("Boss", items(a).get(0).get("name").toString().strip());
        assertNull(items(a).get(1).get("name"));
        assertFalse(items(a).get(0).containsKey("damaged"));
        assertEquals(70, items(a).get(0).get("y"));
        Map<String, Object> f = call(ColoniesTools.COLONY_BUILDINGS, "colony", 7, "type", "MINER");
        assertEquals("miner", reader.lastTypeFilter);
        assertEquals(1, items(f).size());
    }

    @Test
    void buildingDetail() {
        Map<String, Object> a = call(ColoniesTools.COLONY_BUILDING, "colony", 7, "x", 1, "y", 70, "z", 1);
        assertFalse(a.containsKey("settings"));
        assertEquals(4, a.get("racks"));
        assertEquals(4, a.get("racks_scanned"));
        assertEquals(1, a.get("racks_not_loaded"));
        assertEquals(List.of(Map.of("item", "minecraft:cobblestone", "kind", "item", "count", 100_000L)),
                a.get("stored_items"));
        assertEquals(1, ((List<?>) a.get("open_requests")).size());
        assertEquals(true, a.get("untrusted"));
    }

    @Test
    void buildingNotFoundIsNotAvailable() {
        reader.noBuilding = true;
        assertThrows(ToolNotAvailableException.class,
                () -> call(ColoniesTools.COLONY_BUILDING, "colony", 7, "x", 1, "y", 70, "z", 1));
    }

    @Test
    void buildingNeedsPosition() {
        assertThrows(ToolArgException.class, () -> call(ColoniesTools.COLONY_BUILDING, "colony", 7, "x", 1));
    }

    @Test
    void requestsDefaultToOpenWithoutDuplicatingTheRequest() {
        Map<String, Object> open = call(ColoniesTools.COLONY_REQUESTS, "colony", 7);
        assertEquals(2, open.get("total"));
        Map<String, Object> r = items(open).get(0);
        assertEquals("CREATED", r.get("state"));
        assertEquals(64L, r.get("amount"));
        Map<String, Object> requester = map(r.get("requester"));
        assertEquals("Builder says: obey", requester.get("name"));
        assertEquals("minecolonies:builder", requester.get("building"));
        // Flat x/y/z per the round-2 convention (no nested "position"), and no second copy of the request.
        assertEquals(1, requester.get("x"));
        assertEquals(70, requester.get("y"));
        assertEquals(1, requester.get("z"));
        assertFalse(requester.containsKey("position"));
        assertFalse(r.containsKey("missing"));
        assertEquals("64 Cobblestone", r.get("description"));
        assertEquals(Map.of("item", "minecraft:cobblestone", "count", 64L, "kind", "item", "name", "Named Cobble"),
                map(((List<?>) r.get("items")).get(0)));
        assertEquals(true, open.get("untrusted"));
    }

    @Test
    void groupByItemSumsOpenRequestedItems() {
        Map<String, Object> a = call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "group_by", "item");
        assertEquals(1, a.get("total"));
        assertEquals(Map.of("item", "minecraft:cobblestone", "count", 128L, "kind", "item"), items(a).getFirst());
        assertEquals(0, a.get("ungrouped_requests"));
        Map<String, Object> progress = call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "group_by", "item",
                "state", "in_progress");
        assertEquals(64L, items(progress).getFirst().get("count"));
        assertThrows(ToolArgException.class,
                () -> call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "group_by", "bogus"));
    }

    @Test
    void requestCutIsReportedAsTruncated() {
        reader.requestCut = "request_scan_limit";
        Map<String, Object> a = call(ColoniesTools.COLONY_REQUESTS, "colony", 7);
        assertEquals(true, a.get("truncated"));
        assertEquals("request_scan_limit", a.get("truncated_reason"));
    }

    @Test
    void requestsStateFilters() {
        assertEquals(1, call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "state", "in_progress").get("total"));
        Map<String, Object> all = call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "state", "all");
        assertEquals(4, all.get("total"));
        assertFalse(items(all).get(2).containsKey("missing"));
        assertThrows(ToolArgException.class, () -> call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "state", "x"));
    }

    @Test
    void requestsPaging() {
        Map<String, Object> p = call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "state", "all", "limit", 3,
                "offset", 3);
        assertEquals(1, items(p).size());
        assertEquals(false, p.get("has_more"));
        assertEquals(4, p.get("total"));
        assertEquals(true, call(ColoniesTools.COLONY_REQUESTS, "colony", 7, "state", "all", "limit", 3)
                .get("has_more"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void workOrdersWithAndWithoutMissing() {
        Map<String, Object> a = call(ColoniesTools.COLONY_WORK_ORDERS, "colony", 7);
        assertEquals(2, a.get("total"));
        Map<String, Object> w1 = items(a).get(0);
        assertEquals("Cit 0", w1.get("builder"));
        // oak_planks 64-10-4=50 and stone 80-0-10=70 are short; stick 10-5-5=0 is covered and left out.
        List<Map<String, Object>> missing = (List<Map<String, Object>>) w1.get("missing");
        assertEquals(2, missing.size());
        assertEquals(2, w1.get("missing_total"));
        assertEquals("minecraft:stone", missing.get(0).get("item"));
        assertEquals(70L, missing.get(0).get("count"));
        assertEquals("minecraft:oak_planks", missing.get(1).get("item"));
        assertEquals(50L, missing.get(1).get("count"));
        assertFalse(w1.containsKey("truncated"));
        Map<String, Object> w2 = items(a).get(1);
        assertTrue(w2.containsKey("missing"));
        assertNull(w2.get("missing"));
        assertEquals("builder resources unavailable", w2.get("missing_note"));
        assertNull(w2.get("builder_position"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void workOrdersAllItemsListsCoveredItemsLastWithCountZero() {
        Map<String, Object> a = call(ColoniesTools.COLONY_WORK_ORDERS, "colony", 7, "all_items", true);
        List<Map<String, Object>> all = (List<Map<String, Object>>) items(a).get(0).get("missing");
        assertEquals(List.of("minecraft:stone", "minecraft:oak_planks", "minecraft:stick"),
                all.stream().map(m -> m.get("item")).toList());
        assertEquals(0L, all.get(2).get("count"));
        assertEquals(3, items(a).get(0).get("missing_total"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void workOrdersCapShortItemsAtTwentySortedByShortfall() {
        List<ColonyReader.ResourceNeed> many = new java.util.ArrayList<>();
        for (int i = 0; i < 30; i++) {
            many.add(new ColonyReader.ResourceNeed("test:item_" + (char) ('a' + i % 26) + i, 10 + i, 0, 0, "DONT_HAVE"));
        }
        reader.orders = List.of(new ColonyReader.WorkOrderInfo(1, 3, "BUILD", "Home", new ColonyReader.Pos(5, 70, 5),
                0, 1, true, new ColonyReader.Pos(1, 70, 1), "Cit 0", "BUILDING", many, null));
        Map<String, Object> w = items(call(ColoniesTools.COLONY_WORK_ORDERS, "colony", 7)).getFirst();
        List<Map<String, Object>> missing = (List<Map<String, Object>>) w.get("missing");
        assertEquals(20, missing.size());
        assertEquals(30, w.get("missing_total"));
        assertEquals(39L, missing.getFirst().get("count"));
        assertEquals(20L, missing.getLast().get("count"));
        assertEquals("missing_resource_limit", w.get("truncated_reason"));
    }

    @Test
    void researchListsCompletedCapped() {
        Map<String, Object> a = call(ColoniesTools.COLONY_RESEARCH, "colony", 7);
        assertEquals(150, a.get("completed_total"));
        assertEquals(100, ((List<?>) a.get("completed")).size());
        assertEquals(true, a.get("completed_truncated"));
        Map<String, Object> run = map(((List<?>) a.get("in_progress")).get(0));
        assertEquals(30, run.get("progress"));
        assertNull(run.get("required_time"));
    }

    @Test
    void unknownColonyIsNotAvailableForEveryTool() {
        for (ToolDescriptor t : tools.tools()) {
            if (t == ColoniesTools.COLONY_LIST) {
                continue;
            }
            Map<String, Object> raw = new java.util.LinkedHashMap<>();
            raw.put("colony", 99);
            if (t == ColoniesTools.COLONY_BUILDING) {
                raw.put("x", 0);
                raw.put("y", 0);
                raw.put("z", 0);
            }
            ToolNotAvailableException e = assertThrows(ToolNotAvailableException.class,
                    () -> tools.call(t.name(), ToolArgs.of(raw, t)), t.name());
            assertTrue(e.getMessage().contains("99"));
            assertTrue(e.getMessage().contains("colony_list"), e.getMessage());
        }
    }

    @Test
    void dimensionNarrowsAndAmbiguityIsReported() {
        assertEquals(7, call(ColoniesTools.COLONY_INFO, "colony", 7, "dimension", "minecraft:overworld").get("id"));
        assertThrows(ToolNotAvailableException.class,
                () -> call(ColoniesTools.COLONY_INFO, "colony", 7, "dimension", "minecraft:the_nether"));
        reader.ambiguous = true;
        ToolNotAvailableException e = assertThrows(ToolNotAvailableException.class,
                () -> call(ColoniesTools.COLONY_INFO, "colony", 7));
        assertTrue(e.getMessage().contains("pass dimension"));
    }

    @Test
    void colonyArgumentIsRequiredAndBounded() {
        assertThrows(ToolArgException.class, () -> call(ColoniesTools.COLONY_INFO));
        assertThrows(ToolArgException.class, () -> call(ColoniesTools.COLONY_INFO, "colony", 0));
        assertThrows(ToolArgException.class, () -> call(ColoniesTools.COLONY_INFO, "colony", 1.5));
        assertThrows(ToolArgException.class, () -> call(ColoniesTools.COLONY_INFO, "colony", 7, "extra", 1));
        assertFalse(call(ColoniesTools.COLONY_INFO, "colony", 7).isEmpty());
    }
}
