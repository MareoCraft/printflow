package com.printflow.tenant;

import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Resolves the active shop ID strictly from the authenticated server-side TenantContext.
 */
@Component
public class TenantContextResolver {

    public Optional<Long> resolveCurrentShopId() {
        return TenantContext.getShopId();
    }

    public Long requireCurrentShopId() {
        return TenantContext.requireShopId();
    }
}
