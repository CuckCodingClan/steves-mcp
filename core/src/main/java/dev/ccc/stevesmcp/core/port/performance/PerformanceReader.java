package dev.ccc.stevesmcp.core.port.performance;

/** Reads server load. Called on the game thread only; must stay within a small time and item budget. */
public interface PerformanceReader {

    TickReport tickReport();
}
