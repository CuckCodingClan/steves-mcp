package dev.ccc.stevesmcp.mod.storage;

import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Query;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ItemMatcher {
    private final List<Item> items;
    private final Set<Item> lookup;
    private final boolean cut;

    private ItemMatcher(List<Item> items, boolean cut) {
        this.items = List.copyOf(items);
        this.lookup = Set.copyOf(items);
        this.cut = cut;
    }

    public static ItemMatcher of(Query query) {
        if (query.item() != null) {
            var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(query.item()))
                    .orElseThrow(() -> new ToolArgException("Unknown item; find its id with list_registry"));
            return new ItemMatcher(List.of(item), false);
        }
        var tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(query.tag()));
        var items = new ArrayList<Item>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            if (items.size() >= 256) return new ItemMatcher(items, true);
            items.add(holder.value());
        }
        return new ItemMatcher(items, false);
    }

    public List<Item> items() { return items; }
    public boolean matches(ItemStack stack) { return !stack.isEmpty() && lookup.contains(stack.getItem()); }
    public boolean matches(Item item) { return lookup.contains(item); }
    public boolean cut() { return cut; }
}
