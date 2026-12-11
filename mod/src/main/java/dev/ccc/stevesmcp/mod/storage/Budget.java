package dev.ccc.stevesmcp.mod.storage;

public final class Budget {
    private long remaining = 200_000;
    private final long started = System.nanoTime();
    private String reason;

    public boolean take() {
        if (System.nanoTime() - started >= 40_000_000L) { truncate("time"); return false; }
        if (remaining <= 0) { truncate("budget"); return false; }
        remaining--;
        return true;
    }

    public void truncate(String why) { if (reason == null) reason = why; }
    public String reason() { return reason; }
    public long elapsedMillis() { return (System.nanoTime() - started) / 1_000_000L; }
}
