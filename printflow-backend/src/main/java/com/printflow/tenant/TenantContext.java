package com.printflow.tenant;

import java.util.Optional;

/**
 * Thread-local holder for the authenticated tenant (shop) identity.
 * Populated exclusively by server-side authentication filters — never from frontend request parameters.
 */
public final class TenantContext {

    private static final ThreadLocal<Long> CURRENT_SHOP_ID = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void setShopId(Long shopId) {
        CURRENT_SHOP_ID.set(shopId);
    }

    public static Optional<Long> getShopId() {
        return Optional.ofNullable(CURRENT_SHOP_ID.get());
    }

    public static Long requireShopId() {
        Long shopId = CURRENT_SHOP_ID.get();
        if (shopId == null) {
            throw new IllegalStateException("Tenant context is not set for the current request.");
        }
        return shopId;
    }

    public static void clear() {
        CURRENT_SHOP_ID.remove();
    }
}
