package com.printflow.auth;

import java.util.Set;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        Long userId,
        Long shopId,
        String email,
        String fullName,
        String actorType,
        String roleCode,
        Set<String> permissions
) {
    public static AuthResponse from(String token, long expiresInMs, PrintFlowPrincipal p) {
        return new AuthResponse(
                token,
                "Bearer",
                expiresInMs,
                p.userId(),
                p.shopId(),
                p.email(),
                p.fullName(),
                p.actorType(),
                p.roleCode(),
                p.permissions()
        );
    }
}
