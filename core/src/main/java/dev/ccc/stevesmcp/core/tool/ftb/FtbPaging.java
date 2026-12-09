package dev.ccc.stevesmcp.core.tool.ftb;

import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import java.util.Map;

final class FtbPaging {
    static final int DEFAULT_LIMIT = 25;

    private FtbPaging() {
    }

    static Map<String, Object> properties(String rows, int defaultLimit) {
        return Schemas.props(
                "offset", Schemas.integer(0, Integer.MAX_VALUE, rows + " to skip. Default 0."),
                "limit", Schemas.integer(1, Paging.MAX_LIMIT,
                        "Maximum " + rows + ". Default " + defaultLimit + ", max " + Paging.MAX_LIMIT + "."));
    }

    static Paging read(ToolArgs args, int defaultLimit) {
        return new Paging(args.optionalInt("offset", 0, 0, Integer.MAX_VALUE),
                args.optionalInt("limit", defaultLimit, 1, Paging.MAX_LIMIT));
    }
}
