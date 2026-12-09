package dev.ccc.stevesmcp.core.tool;

/** A block position in a dimension (registry id such as {@code minecraft:overworld}). */
public record BlockPosition(String dimension, int x, int y, int z) {
}
