// Adapted from aomarai/minecraft-mcp (MIT), core/.../EventBuffer.java
package dev.ccc.stevesmcp.core.port.world;

import dev.ccc.stevesmcp.core.text.UntrustedText;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A bounded record of recent game events that clients read by cursor. The mod publishes on the server thread; the
 * newest {@code capacity} events are kept. Text is cleaned on the way in (and is still untrusted).
 */
public final class EventBuffer {

    public static final int CAPACITY = 500;
    public static final int MAX_TEXT = 256;
    public static final int MAX_PLAYER = 64;
    public static final List<String> TYPES = List.of("chat", "join", "leave", "death", "advancement");

    /** {@code sequence} starts at 1 in every run. */
    public record Event(long sequence, Instant time, String type, String player, String text) {
    }

    /**
     * @param dropped events between the cursor and the oldest kept event that were thrown away unread
     * @param reset   true when the cursor was ahead of the feed or from another run: the newest events are returned
     */
    public record EventPage(List<Event> events, long latest, long dropped, boolean reset, String run) {
    }

    private final int capacity;
    private final Clock clock;
    private final ArrayDeque<Event> events = new ArrayDeque<>();
    private final String run = UUID.randomUUID().toString();
    private long latest;

    public EventBuffer() {
        this(CAPACITY, Clock.systemUTC());
    }

    public EventBuffer(int capacity, Clock clock) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        this.capacity = capacity;
        this.clock = clock;
    }

    public String run() {
        return run;
    }

    /** Short lock, no I/O: safe on the server thread. */
    public synchronized void publish(String type, String player, String text) {
        Objects.requireNonNull(type, "type");
        latest++;
        events.addLast(new Event(latest, clock.instant(), type,
                UntrustedText.clean(player, MAX_PLAYER), UntrustedText.clean(text, MAX_TEXT)));
        if (events.size() > capacity) {
            events.removeFirst();
        }
    }

    /**
     * Events with a sequence greater than {@code after}, oldest first, at most {@code limit}. A negative
     * {@code after} means "the newest {@code limit} events". {@code sentRun} is the run id the cursor came from, or
     * null; a cursor from another run is answered as a reset.
     */
    public synchronized EventPage read(long after, int limit, String sentRun) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
        List<Event> all = List.copyOf(events);
        boolean reset = after > latest || sentRun != null && !sentRun.equals(run);
        if (after < 0 || reset) {
            return new EventPage(all.subList(Math.max(0, all.size() - limit), all.size()), latest, 0, reset, run);
        }
        long dropped = all.isEmpty() ? 0 : Math.max(0, all.get(0).sequence() - (after + 1));
        List<Event> newer = all.stream().filter(e -> e.sequence() > after).limit(limit).toList();
        return new EventPage(newer, latest, dropped, false, run);
    }
}
