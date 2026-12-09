package dev.ccc.stevesmcp.mod;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Registry ids that never throw. On a big modpack some objects are not in their registry (a mod creates a recipe
 * type or block entity type without registering it), so {@code registry.getKey(value)} is null and
 * {@code .toString()} on it would fail the whole tool. These helpers answer {@code unregistered:<class name>}
 * instead.
 */
public final class Ids {

    public static final String UNREGISTERED = "unregistered:";

    private Ids() {
    }

    /** The registry id of {@code value}, or {@code unregistered:<class name>}. Never throws. */
    public static <T> String id(Registry<T> registry, @Nullable T value) {
        if (value == null) {
            return UNREGISTERED + "null";
        }
        try {
            ResourceLocation key = registry.getKey(value);
            if (key != null) {
                return key.toString();
            }
        } catch (RuntimeException e) {
            // fall through: treat as unregistered
        }
        return UNREGISTERED + value.getClass().getName();
    }

    /** The id of a holder (dynamic registries: enchantments, effects, chemicals, ...). Never throws. */
    public static String id(@Nullable Holder<?> holder) {
        if (holder == null) {
            return UNREGISTERED + "null";
        }
        try {
            var key = holder.unwrapKey();
            if (key.isPresent()) {
                return key.get().location().toString();
            }
            Object value = holder.value();
            return UNREGISTERED + (value == null ? "null" : value.getClass().getName());
        } catch (RuntimeException e) {
            return UNREGISTERED + holder.getClass().getName();
        }
    }

    /** {@code String.valueOf} for an id object a mod hands out (may be null): {@code unregistered:null}. */
    public static String text(@Nullable Object id) {
        return id == null ? UNREGISTERED + "null" : id.toString();
    }
}
