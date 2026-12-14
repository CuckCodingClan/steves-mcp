package dev.ccc.stevesmcp.mod.integration.world;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.world.WorldReader.NamedEntry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;

/**
 * Item, block and fluid ids with their English display names for {@code resolve_item}. The names come from
 * {@link Language#getInstance()}, which on a dedicated server holds en_us (vanilla plus the mod language files
 * NeoForge's LanguageHook adds); an id without a translation gets a null name. Built once, registries are frozen.
 */
final class NamedEntries {

    private static List<NamedEntry> all;

    private NamedEntries() {
    }

    static synchronized List<NamedEntry> all() {
        if (all == null) {
            all = build();
        }
        return all;
    }

    private static List<NamedEntry> build() {
        Language lang = Language.getInstance();
        List<NamedEntry> out = new ArrayList<>();
        for (var item : BuiltInRegistries.ITEM) {
            try {
                if (item != Items.AIR) {
                    add(out, "item", BuiltInRegistries.ITEM.getKey(item), name(lang, item.getDescriptionId()));
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        for (var block : BuiltInRegistries.BLOCK) {
            try {
                if (block.asItem() == Items.AIR) { // blocks with an item are already listed as items
                    add(out, "block", BuiltInRegistries.BLOCK.getKey(block), name(lang, block.getDescriptionId()));
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            try {
                boolean flowing = fluid instanceof FlowingFluid f && f.getSource() != fluid;
                if (!flowing && fluid != net.minecraft.world.level.material.Fluids.EMPTY) {
                    add(out, "fluid", BuiltInRegistries.FLUID.getKey(fluid),
                            name(lang, fluid.getFluidType().getDescriptionId()));
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return List.copyOf(out);
    }

    private static void add(List<NamedEntry> out, String kind, ResourceLocation id, String name) {
        out.add(new NamedEntry(id.toString(), name, kind, id.getNamespace()));
    }

    private static String name(Language lang, String key) {
        return lang.has(key) ? lang.getOrDefault(key) : null;
    }
}
