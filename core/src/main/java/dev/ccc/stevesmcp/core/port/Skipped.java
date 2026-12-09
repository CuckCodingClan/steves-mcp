package dev.ccc.stevesmcp.core.port;

/**
 * Counts list elements a reader or tool skipped during the current tool call because mapping them threw (an odd
 * modded entry must not fail a whole list). Readers call {@link #one} in the catch around one element; the tool
 * dispatcher resets the count before each call and adds {@code skipped} to the answer when it is above 0.
 *
 * <p>Per thread: a tool call runs entirely on the game thread, so the count belongs to the running call.
 */
public final class Skipped {

    private static final System.Logger LOG = System.getLogger("stevesmcp");
    private static final ThreadLocal<int[]> COUNT = ThreadLocal.withInitial(() -> new int[1]);

    private Skipped() {
    }

    /** One element was skipped because of {@code error}. */
    public static void one(Throwable error) {
        COUNT.get()[0]++;
        LOG.log(System.Logger.Level.DEBUG, "skipped a list element that could not be read", error);
    }

    /** The count so far in this call, and resets it to 0. */
    public static int take() {
        int[] c = COUNT.get();
        int n = c[0];
        c[0] = 0;
        return n;
    }
}
