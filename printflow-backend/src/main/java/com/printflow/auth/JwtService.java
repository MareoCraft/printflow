package com.printflow.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(JwtProperties properties) {
        if (properties.getSecret() == null || properties.getSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("printflow.jwt.secret must be at least 32 bytes long");
        }
        this.signingKey = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
        this.expirationMs = properties.getExpirationMs();
    }

    public String generateToken(PrintFlowPrincipal principal) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(expirationMs);

        var builder = Jwts.builder()
                .subject(String.valueOf(principal.userId()))
                .claim("email", principal.email())
                .claim("fullName", principal.fullName())
                .claim("actorType", principal.actorType())
                .claim("role", principal.roleCode())
                .claim("permissions", new ArrayList<>(principal.permissions()))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey);

        if (principal.shopId() != null) {
            builder.claim("shopId", principal.shopId());
        }
        return builder.compact();
    }

    public PrintFlowPrincipal parseAndValidate(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Long userId = Long.valueOf(claims.getSubject());
        Number shopIdNum = claims.get("shopId", Number.class);
        Long shopId = shopIdNum != null ? shopIdNum.longValue() : null;
        String email = claims.get("email", String.class);
        String fullName = claims.get("fullName", String.class);
        String actorType = claims.get("actorType", String.class);
        String roleCode = claims.get("role", String.class);

        Set<String> permissions = new HashSet<>();
        Object rawPerms = claims.get("permissions");
        if (rawPerms instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null) {
                    permissions.add(item.toString());
                }
            }
        }
        return new PrintFlowPrincipal(userId, shopId, email, fullName, actorType, roleCode, permissions);
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}
