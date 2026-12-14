package dev.ccc.stevesmcp.core.tool.waystones;

import dev.ccc.stevesmcp.core.port.waystones.WaystoneReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;

/** The optional centre of a waystone query: x/y/z (+ dimension) or an online player, never both. */
final class WaystoneCentre {
    private static final String PLAYER_NAME = "[A-Za-z0-9_]{1,16}";

    private WaystoneCentre() {
    }

    /** The centre, or null when neither coordinates nor a player were given. */
    static BlockPosition of(ToolArgs args, WaystoneReader reader) {
        String player = args.optionalString("player", null, 16);
        boolean hasX = has(args, "x", -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT);
        boolean hasY = has(args, "y", Schemas.MIN_Y, Schemas.MAX_Y);
        boolean hasZ = has(args, "z", -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT);
        boolean anyXyz = hasX || hasY || hasZ;
        if (player != null) {
            if (!player.matches(PLAYER_NAME)) {
                throw new ToolArgException("Invalid player name");
            }
            if (anyXyz || args.optionalResourceId("dimension", null) != null) {
                throw new ToolArgException("Give either player or x/y/z/dimension, not both");
            }
            return reader.playerPosition(player);
        }
        if (!anyXyz) {
            return null;
        }
        if (!(hasX && hasY && hasZ)) {
            throw new ToolArgException("Give all of x, y and z (or a player)");
        }
        return args.position();
    }

    private static boolean has(ToolArgs args, String name, int min, int max) {
        return args.optionalInt(name, Integer.MIN_VALUE, min, max) != Integer.MIN_VALUE;
    }
}
