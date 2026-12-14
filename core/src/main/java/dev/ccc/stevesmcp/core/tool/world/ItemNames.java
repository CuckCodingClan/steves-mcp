package dev.ccc.stevesmcp.core.tool.world;

import dev.ccc.stevesmcp.core.port.world.WorldReader.NamedEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Ranks registry entries against player text: exact name, then prefix, then whole word, then substring. A match on
 * the display name beats the same match on the id. Ties: kind (item, block, fluid), shorter name, id.
 */
public final class ItemNames {

    static final List<String> KINDS = List.of("item", "block", "fluid");

    private ItemNames() {
    }

    private record Scored(NamedEntry entry, int score) {
    }

    /** Matches of {@code text} in {@code entries}, best first; empty text matches nothing. */
    public static List<NamedEntry> rank(List<NamedEntry> entries, String text) {
        String needle = normalize(text);
        List<Scored> hits = new ArrayList<>();
        if (!needle.isEmpty()) {
            for (NamedEntry e : entries) {
                int name = e.name() == null ? Integer.MAX_VALUE : level(normalize(e.name()), needle) * 2;
                int path = level(normalize(e.id().substring(e.id().indexOf(':') + 1)), needle) * 2 + 1;
                int id = level(normalize(e.id()), needle) * 2 + 1;
                int best = Math.min(name, Math.min(path, id));
                if (best < 8) {
                    hits.add(new Scored(e, best));
                }
            }
        }
        hits.sort(Comparator.comparingInt(Scored::score)
                .thenComparingInt((Scored s) -> KINDS.indexOf(s.entry().kind()))
                .thenComparingInt(s -> s.entry().name() == null ? s.entry().id().length() : s.entry().name().length())
                .thenComparing(s -> s.entry().id()));
        return hits.stream().map(Scored::entry).toList();
    }

    /** 0 exact, 1 prefix, 2 word, 3 substring, 4 no match. */
    private static int level(String haystack, String needle) {
        if (haystack.equals(needle)) {
            return 0;
        }
        if (haystack.startsWith(needle)) {
            return 1;
        }
        if (haystack.contains(" " + needle)) {
            return 2;
        }
        return haystack.contains(needle) ? 3 : 4;
    }

    /** Lower case; underscores, slashes and colons become spaces so ids and names compare alike. */
    static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[_/:]+", " ").replaceAll("\\s+", " ").strip();
    }
}
