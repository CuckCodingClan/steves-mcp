package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.mekanism.MekanismData;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mekanism.common.content.qio.IQIOFrequencyHolder;
import mekanism.common.content.qio.QIODriveData;
import mekanism.common.content.qio.QIOFrequency;
import mekanism.common.lib.inventory.HashedItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** QIO frequency reads. Only the frequency API is used; nothing is inserted, extracted or created. */
final class MekanismQioScan {

    private MekanismQioScan() {
    }

    /** The valid frequency of a QIO block, or null. {@code getQIOFrequency} only looks it up and never creates one. */
    static QIOFrequency frequencyOrNull(BlockEntity be) {
        if (!(be instanceof IQIOFrequencyHolder holder)) {
            return null;
        }
        QIOFrequency f = holder.getQIOFrequency();
        return f == null || !f.isValid() || f.isRemoved() ? null : f;
    }

    private static QIOFrequency frequency(BlockEntity be) {
        if (!(be instanceof IQIOFrequencyHolder)) {
            throw new ToolNotAvailableException("not a QIO block: "
                    + Ids.id(BuiltInRegistries.BLOCK_ENTITY_TYPE, be.getType()));
        }
        QIOFrequency f = frequencyOrNull(be);
        if (f == null) {
            throw new ToolNotAvailableException("this QIO block has no frequency set");
        }
        return f;
    }

    static MekanismData.QioInfo info(BlockEntity be) {
        QIOFrequency f = frequency(be);
        List<MekanismData.QioDrive> drives = new ArrayList<>();
        for (QIODriveData d : f.getAllDrives()) {
            try {
                QIODriveData.QIODriveKey key = d.getKey();
                BlockPos at = key.holder().getBlockPos();
                ItemStack stack = key.getDriveStack();
                drives.add(new MekanismData.QioDrive(Ids.id(BuiltInRegistries.ITEM, stack.getItem()),
                        at.getX(), at.getY(), at.getZ(), key.driveSlot(), d.getTotalCount(), d.getCountCapacity(),
                        d.getTotalTypes(), d.getTypeCapacity()));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new MekanismData.QioInfo(true, f.getName(), f.getTotalItemCount(), f.getTotalItemCountCapacity(),
                f.getTotalItemTypes(false), f.getTotalItemTypeCapacity(), drives);
    }

    static MekanismData.QioItems items(BlockEntity be) {
        QIOFrequency f = frequency(be);
        // The map is live and only mutated on the server thread, which is where we are.
        Iterable<MekanismData.QioStack> stacks = () -> f.getItemDataMap().entrySet().stream().map(e -> {
            try {
                ItemStack template = e.getKey().getInternalStack();
                return new MekanismData.QioStack(Ids.id(BuiltInRegistries.ITEM, template.getItem()),
                        e.getValue().getCount(), MekanismBlockScan.customName(template), e.getKey().hashCode());
            } catch (RuntimeException | LinkageError err) {
                Skipped.one(err);
                return null;
            }
        }).iterator();
        return new MekanismData.QioItems(true, f.getName(), stacks);
    }
}
