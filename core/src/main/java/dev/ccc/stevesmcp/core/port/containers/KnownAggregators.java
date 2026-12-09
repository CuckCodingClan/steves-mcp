package dev.ccc.stevesmcp.core.port.containers;

/**
 * Blocks whose item handler shows the contents of other containers. Counting them next to the containers they
 * aggregate would count every item twice, so scans leave them out (they stay readable one by one). Matching is by
 * block id text only, so there is no compile dependency on the mods.
 */
public final class KnownAggregators {

    private KnownAggregators() {
    }

    /**
     * Single private list of the known aggregators:
     * <ul>
     *   <li>{@code functionalstorage}: drawer controllers and their extensions (path contains "controller");</li>
     *   <li>{@code sophisticatedstorage}: the controller and the storage IO/input/output/link blocks that expose the
     *       controller's handler (ids other than "controller" are from memory, UNVERIFIED; a wrong id only means
     *       one block is not skipped).</li>
     * </ul>
     * Ender drawers (shared inventory per frequency) are not listed here; the reader de-duplicates by handler
     * identity instead.
     */
    public static boolean isAggregator(String blockId) {
        int colon = blockId.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : blockId.substring(0, colon);
        String path = colon < 0 ? blockId : blockId.substring(colon + 1);
        return switch (namespace) {
            case "functionalstorage" -> path.contains("controller");
            case "sophisticatedstorage" -> path.contains("controller")
                    || path.startsWith("storage_io") || path.startsWith("storage_input")
                    || path.startsWith("storage_output") || path.startsWith("storage_link");
            default -> false;
        };
    }
}
