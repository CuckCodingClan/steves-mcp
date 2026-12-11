package dev.ccc.stevesmcp.mod.integration.refinedstorage;

import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.list.ResourceList;
import com.refinedmods.refinedstorage.api.storage.root.RootStorageImpl;
import java.lang.reflect.Field;
import java.util.stream.Stream;

/** RS 2.0.9's public RootStorage#getAll copies every entry. Prefer its read-only key view. */
final class RsResourceView {
    private static final Field FIELD = listField();
    private RsResourceView() {}

    private static Field listField() {
        try {
            Field field = RootStorageImpl.class.getDeclaredField("list");
            return field.trySetAccessible() ? field : null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    private static ResourceList list(StorageNetworkComponent storage) {
        if (FIELD != null && FIELD.getDeclaringClass().isInstance(storage)) {
            try {
                if (FIELD.get(storage) instanceof ResourceList list) return list;
            } catch (IllegalAccessException ignored) {
                // Fall back to the public API when RS internals change.
            }
        }
        return null;
    }

    static int size(StorageNetworkComponent storage) {
        ResourceList list = list(storage);
        return list == null ? storage.getAll().size() : list.getAll().size();
    }

    static Stream<ResourceAmount> entries(StorageNetworkComponent storage) {
        ResourceList list = list(storage);
        return list == null ? storage.getAll().stream()
                : list.getAll().stream().map(key -> new ResourceAmount(key, list.get(key)));
    }
}
