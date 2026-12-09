package dev.ccc.stevesmcp.core.tool.containers;

import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import java.util.Map;

final class ContainerInputs {
    private static final int DEFAULT_LIMIT = 25;

    private ContainerInputs() {
    }

    static String player(ToolArgs args) {
        String player = args.optionalString("player", null, 16);
        if (player != null && !player.matches("[A-Za-z0-9_]{1,16}")) {
            throw new ToolArgException("player must be a Minecraft player name; use list_players");
        }
        return player;
    }

    static Map<String, Object> pagingSchema() {
        return Schemas.props("offset", Schemas.integer(0, Integer.MAX_VALUE, "Page offset. Default 0."),
                "limit", Schemas.integer(1, Paging.MAX_LIMIT, "Page size. Default 25, max 200."));
    }

    static Paging paging(ToolArgs args) {
        return new Paging(args.optionalInt("offset", 0, 0, Integer.MAX_VALUE),
                args.optionalInt("limit", DEFAULT_LIMIT, 1, Paging.MAX_LIMIT));
    }
}
