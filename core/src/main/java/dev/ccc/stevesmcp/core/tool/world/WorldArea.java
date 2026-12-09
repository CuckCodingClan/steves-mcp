package dev.ccc.stevesmcp.core.tool.world;

import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;

/** Resolve explicit coordinates or a bounded area around an online player. */
record WorldArea(String dimension, int x1, int y1, int z1, int x2, int y2, int z2) {
    private static final String[] BOX = {"min_x", "min_y", "min_z", "max_x", "max_y", "max_z"};

    static BlockPosition entityCenter(WorldReader reader, ToolArgs args) {
        if (args.optionalString("player", null, 36) == null) {
            return args.position();
        }
        rejectCoordinates(args, "x", "y", "z");
        return playerCenter(reader, args);
    }

    static WorldArea box(WorldReader reader, ToolArgs args) {
        WorldArea area;
        if (args.optionalString("player", null, 36) != null) {
            rejectCoordinates(args, BOX);
            int radius = args.optionalInt("radius", 8, 1, 15);
            BlockPosition p = playerCenter(reader, args);
            area = new WorldArea(p.dimension(), p.x() - radius, p.y() - radius, p.z() - radius,
                    p.x() + radius, p.y() + radius, p.z() + radius);
        } else {
            if (args.optionalInt("radius", 0, 1, 15) != 0) {
                throw new ToolArgException("radius requires a player; otherwise supply all six min/max coordinates");
            }
            String dim = args.optionalResourceId("dimension", Schemas.DEFAULT_DIMENSION);
            int n = Schemas.COORDINATE_LIMIT;
            area = new WorldArea(dim, args.requiredInt("min_x", -n, n),
                    args.requiredInt("min_y", Schemas.MIN_Y, Schemas.MAX_Y), args.requiredInt("min_z", -n, n),
                    args.requiredInt("max_x", -n, n), args.requiredInt("max_y", Schemas.MIN_Y, Schemas.MAX_Y),
                    args.requiredInt("max_z", -n, n));
        }
        if (area.x1 > area.x2 || area.y1 > area.y2 || area.z1 > area.z2) {
            throw new ToolArgException("min_x/min_y/min_z must not be greater than max_x/max_y/max_z");
        }
        long volume = ((long) area.x2 - area.x1 + 1) * ((long) area.y2 - area.y1 + 1) * ((long) area.z2 - area.z1 + 1);
        if (volume > WorldTools.MAX_SCAN) {
            throw new ToolArgException("box has " + volume + " positions, at most " + WorldTools.MAX_SCAN + " can be scanned");
        }
        return area;
    }

    private static void rejectCoordinates(ToolArgs args, String... coords) {
        if (args.optionalResourceId("dimension", null) != null) {
            throw new ToolArgException("use either player or explicit coordinates and dimension, not both");
        }
        for (String coord : coords) {
            if (args.optionalInt(coord, Integer.MIN_VALUE, -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT)
                    != Integer.MIN_VALUE) {
                throw new ToolArgException("use either player or explicit coordinates and dimension, not both");
            }
        }
    }

    private static BlockPosition playerCenter(WorldReader reader, ToolArgs args) {
        return reader.playerPosition(WorldTools.playerName(args));
    }
}
