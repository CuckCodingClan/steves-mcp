package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.data.IRequestIdentitiesDataStore;
import com.minecolonies.api.colony.requestsystem.data.IRequestSystemBuildingDataStore;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import com.minecolonies.core.colony.requestsystem.data.StandardDataStoreManager;
import com.minecolonies.core.colony.requestsystem.management.manager.StandardRequestManager;
import java.lang.reflect.Field;
import java.util.Map;

/**
 * MineColonies 1.1.1374 exposes only get-or-create store accessors. Fall back to unavailable, never to those getters.
 *
 * <p>Read paths (checked against the 1.1.1374 jar's field table and tag v1.21.1-1.1.1374-snapshot):
 * <ul>
 * <li>store map: reflection, {@code StandardDataStoreManager.storeMap} (private final Map). The only public read,
 *     {@code IDataStoreManager.get(token, type)}, puts a new store when the token is missing.</li>
 * <li>request index: reflection, {@code StandardRequestManager.requestIdentitiesDataStoreId} (private IToken).
 *     Public {@code IStandardRequestManager.getRequestIdentitiesDataStore()} and
 *     {@code IRequestHandler.getRequestOrNull} both go through that get-or-create call.</li>
 * <li>building store: reflection, {@code AbstractBuilding.rsDataStoreToken} (private IToken). Public
 *     {@code IBuilding.getCitizenForRequest} and {@code getRequesterDisplayName} use the private get-or-create
 *     {@code AbstractBuilding.getDataStore()}.</li>
 * <li>the stores themselves: public API ({@code IRequestIdentitiesDataStore.getIdentities},
 *     {@code IRequestSystemBuildingDataStore.getCitizensByRequest}), plain map reads.</li>
 * </ul>
 */
final class RequestStores {
    private static final Field STORES = field(StandardDataStoreManager.class, "storeMap");
    private static final Field IDENTITIES = field(StandardRequestManager.class, "requestIdentitiesDataStoreId");
    private static final Field BUILDING = field(AbstractBuilding.class, "rsDataStoreToken");

    private RequestStores() {
    }

    static IRequestIdentitiesDataStore identities(IRequestManager manager) {
        return existing(manager, IDENTITIES, manager, IRequestIdentitiesDataStore.class);
    }

    static IRequestSystemBuildingDataStore building(IRequestManager manager, IBuilding building) {
        return existing(manager, BUILDING, building, IRequestSystemBuildingDataStore.class);
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            return field.trySetAccessible() ? field : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static <T> T existing(IRequestManager manager, Field key, Object holder, Class<T> type) {
        if (key == null || STORES == null || !key.getDeclaringClass().isInstance(holder)) {
            return null;
        }
        try {
            if (!(manager.getDataStoreManager() instanceof StandardDataStoreManager stores)
                    || !(key.get(holder) instanceof IToken<?> token)) {
                return null;
            }
            Object value = ((Map<?, ?>) STORES.get(stores)).get(token);
            return type.isInstance(value) ? type.cast(value) : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }
}
