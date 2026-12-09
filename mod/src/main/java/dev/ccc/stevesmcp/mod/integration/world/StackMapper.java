package dev.ccc.stevesmcp.mod.integration.world;

import dev.ccc.stevesmcp.core.port.world.WorldReader;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** Item stack to {@link WorldReader.StackInfo}. Bounded: at most 8 enchantments. */
final class StackMapper {

    private static final int MAX_ENCHANTMENTS = 8;

    private StackMapper() {
    }

    static String id(Holder<?> holder) {
        return holder.unwrapKey().map(key -> key.location().toString()).orElse("unknown");
    }

    static WorldReader.StackInfo map(ItemStack stack, boolean detail) {
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        Component custom = stack.get(DataComponents.CUSTOM_NAME);
        String name = custom == null ? null : custom.getString();
        return new WorldReader.StackInfo(item, stack.getCount(), name, detail ? components(stack) : null);
    }

    private static Map<String, Object> components(ItemStack stack) {
        Map<String, Object> out = new LinkedHashMap<>();
        ItemEnchantments enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments != null && !enchantments.isEmpty()) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (var entry : enchantments.entrySet()) {
                if (map.size() >= MAX_ENCHANTMENTS) {
                    break;
                }
                map.put(id(entry.getKey()), entry.getIntValue());
            }
            out.put("enchantments", map);
        }
        if (stack.isDamageableItem()) {
            out.put("damage", stack.getDamageValue());
            out.put("max_damage", stack.getMaxDamage());
        }
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null && potion.potion().isPresent()) {
            out.put("potion", id(potion.potion().get()));
        }
        return out;
    }
}
