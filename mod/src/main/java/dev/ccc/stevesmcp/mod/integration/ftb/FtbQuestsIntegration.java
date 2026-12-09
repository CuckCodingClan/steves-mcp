package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ftb.FtbQuestsTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code ftb_quest_progress}, {@code ftb_quest}. Needs FTB Quests (and with it FTB Teams). */
public final class FtbQuestsIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "ftbquests";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new FtbQuestsTools(new FtbQuestsData());
    }
}
