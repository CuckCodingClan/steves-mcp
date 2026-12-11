package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.mod.storage.Budget;
import dev.ccc.stevesmcp.mod.storage.ItemMatcher;
import dev.ccc.stevesmcp.mod.storage.StorageProbe;
import java.util.LinkedHashMap;
import java.util.List;
import mekanism.common.content.qio.QIOFrequency;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Mekanism QIO frequencies as storage systems. Only reached through StorageProbes after the mod check. */
public final class QioStorageProbe implements StorageProbe {

    public String kind() { return "qio"; }

    public List<Member> identify(ServerLevel level, BlockEntity be) {
        QIOFrequency f = MekanismQioScan.frequencyOrNull(be);
        return f == null ? List.of() : List.of(new Member(f, f, false));
    }

    public Count count(Object handle, ItemMatcher query, Budget budget) {
        QIOFrequency f = (QIOFrequency) handle;
        long amount = 0;
        int variants = 0;
        for (var item : query.items()) {
            // Per item, never getStacksByTag: that fills Mekanism's wildcard cache.
            if (!budget.take()) return new Count(amount, variants, true, null);
            var stacks = f.getStacksByItem(item);
            if (stacks == null) continue;
            for (long n : stacks.values()) {
                amount += n;
                variants++;
            }
        }
        return new Count(amount, variants, false, null);
    }

    public Summary summarize(Object handle, Budget budget) {
        QIOFrequency f = (QIOFrequency) handle;
        var facts = new LinkedHashMap<String, Object>();
        facts.put("items_used", f.getTotalItemCount());
        facts.put("items_total", f.getTotalItemCountCapacity());
        facts.put("types_used", f.getTotalItemTypes(false));
        facts.put("types_total", f.getTotalItemTypeCapacity());
        int drives = 0;
        for (var ignored : f.getAllDrives()) {
            if (!budget.take()) break;
            drives++;
        }
        facts.put("drives", drives);
        return new Summary(true, facts, f.getName());
    }
}
