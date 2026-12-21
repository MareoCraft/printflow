package com.printflow.auth;

import java.util.Set;

/**
 * Authenticated principal stored in Spring SecurityContext.
 * For SHOP_USER, shopId is always populated from the verified JWT/DB — never from client parameters.
 * For PLATFORM_ADMIN, shopId is null.
 */
public record PrintFlowPrincipal(
        Long userId,
        Long shopId,
        String email,
        String fullName,
        String actorType,
        String roleCode,
        Set<String> permissions
) {
    public boolean isPlatformAdmin() {
        return "PLATFORM_ADMIN".equals(actorType);
    }

    public boolean isShopOwner() {
        return "SHOP_USER".equals(actorType) && "SHOP_OWNER".equals(roleCode);
    }
}
