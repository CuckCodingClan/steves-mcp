package dev.ccc.stevesmcp.core.tool.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.ContainerHit;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Link;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Scan;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.SystemHit;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StorageMergeTest {

    static BlockPosition pos(int x) { return new BlockPosition("minecraft:overworld", x, 64, 0); }

    static SystemHit system(String id, String kind, long count) {
        return new SystemHit(id, kind, pos(0), 1, 1, count, 1, false, null, true, Map.of(), null);
    }

    static SystemHit offline(String id) {
        return new SystemHit(id, "ae2", pos(0), 1, 1, 0, 0, false, "not powered", false, Map.of(), null);
    }

    static ContainerHit chest(int x, long count) { return new ContainerHit(pos(x), "minecraft:chest", count, x); }

    static Link toChest(String from, int x, boolean exact) { return new Link(from, "storage_bus", pos(x), null, exact); }

    static Link toSystem(String from, String to) { return new Link(from, "storage_bus", null, to, true); }

    static Scan scan(List<SystemHit> systems, List<ContainerHit> containers, List<Link> links) {
        return new Scan(true, systems, containers, links, List.of(), 1, 0, 1, null, 1, 0, false);
    }

    @Test
    void linkedChestIsViaAndNotAddedTwice() {
        var merged = StorageMerge.merge(scan(List.of(system("ae2#1", "ae2", 140)),
                List.of(chest(1, 40), chest(2, 7)), List.of(toChest("ae2#1", 1, true))));
        assertEquals(147, merged.total());
        assertEquals("ae2#1", merged.via().get(pos(1)).id());
        assertFalse(merged.via().containsKey(pos(2)));
        assertEquals(7, merged.loose());
        assertEquals(1, merged.looseContainers());
        assertTrue(merged.overlaps().isEmpty());
    }

    @Test
    void systemMountedByAnotherIsIncludedNotCounted() {
        var merged = StorageMerge.merge(scan(List.of(system("ae2#1", "ae2", 500), system("ae2#2", "ae2", 400)),
                List.of(), List.of(toSystem("ae2#1", "ae2#2"))));
        assertEquals(500, merged.total());
        assertEquals("ae2#1", merged.contained().get("ae2#2").id());
    }

    @Test
    void cycleCountsTheLargerOne() {
        var merged = StorageMerge.merge(scan(List.of(system("ae2#1", "ae2", 100), system("ae2#2", "ae2", 300)),
                List.of(), List.of(toSystem("ae2#1", "ae2#2"), toSystem("ae2#2", "ae2#1"))));
        assertEquals(300, merged.total());
        assertEquals("ae2#2", merged.contained().get("ae2#1").id());
        assertFalse(merged.contained().containsKey("ae2#2"));
    }

    @Test
    void containerInTwoCountedSystemsIsSubtractedOnce() {
        var merged = StorageMerge.merge(scan(
                List.of(system("ae2#1", "ae2", 100), system("controller#1", "controller", 80)),
                List.of(chest(5, 64)),
                List.of(toChest("ae2#1", 5, true), toChest("controller#1", 5, true))));
        assertEquals(116, merged.total());
        assertEquals(List.of("ae2#1", "controller#1"), merged.overlaps().get(pos(5)).stream().sorted().toList());
    }

    @Test
    void busOnControllerIncludesTheControllerAndItsDrawersAreVia() {
        var merged = StorageMerge.merge(scan(
                List.of(system("ae2#1", "ae2", 100), system("controller#1", "controller", 80)),
                List.of(chest(5, 30)),
                List.of(toSystem("ae2#1", "controller#1"), toChest("controller#1", 5, true))));
        assertEquals(100, merged.total());
        assertEquals("ae2#1", merged.contained().get("controller#1").id());
        assertEquals("ae2#1", merged.via().get(pos(5)).id());
        assertTrue(merged.overlaps().isEmpty());
    }

    @Test
    void offlineSystemDropsItsLinksSoTheChestCountsOnItsOwn() {
        var merged = StorageMerge.merge(scan(List.of(offline("ae2#1")), List.of(chest(1, 40)),
                List.of(toChest("ae2#1", 1, true))));
        assertEquals(40, merged.total());
        assertTrue(merged.via().isEmpty());
    }

    @Test
    void inexactLinkStillCountsTheContainerAndReportsUncertain() {
        var merged = StorageMerge.merge(scan(List.of(system("rs#1", "rs", 300)), List.of(chest(1, 12)),
                List.of(new Link("rs#1", "external_storage", pos(1), null, false))));
        assertEquals(312, merged.total());
        assertEquals("rs#1", merged.uncertain().get(pos(1)).id());
        assertFalse(merged.via().containsKey(pos(1)));
    }

    @Test
    void cutCountIsALowerBoundAndSkipsCorrections() {
        var cut = new SystemHit("rs#1", "rs", pos(0), 1, 1, 50, 1, true, null, true, Map.of(), null);
        var merged = StorageMerge.merge(scan(List.of(cut), List.of(chest(1, 5)), List.of(toChest("rs#1", 1, true))));
        assertEquals(55, merged.total());
    }

    @Test
    void sameContainerTwiceThroughOneSystemIsNotAnOverlap() {
        var merged = StorageMerge.merge(scan(List.of(system("ae2#1", "ae2", 100)), List.of(chest(1, 10)),
                List.of(toChest("ae2#1", 1, true), new Link("ae2#1", "storage_bus", pos(1), null, true))));
        assertEquals(100, merged.total());
        assertTrue(merged.overlaps().isEmpty());
    }

    @Test
    void noSystemsMeansPlainSum() {
        var merged = StorageMerge.merge(scan(List.of(), List.of(chest(1, 3), chest(2, 4)), List.of()));
        assertEquals(7, merged.total());
        assertEquals(2, merged.looseContainers());
    }
}
