package com.printflow.auth;

import com.printflow.audit.AuditService;
import com.printflow.platform.PlatformAdmin;
import com.printflow.platform.PlatformAdminRepository;
import com.printflow.shop.Shop;
import com.printflow.shop.ShopPermission;
import com.printflow.shop.ShopRepository;
import com.printflow.shop.ShopUser;
import com.printflow.shop.ShopUserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AuthService {

    private final ShopUserRepository shopUserRepository;
    private final ShopRepository shopRepository;
    private final PlatformAdminRepository platformAdminRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;

    public AuthService(ShopUserRepository shopUserRepository,
                       ShopRepository shopRepository,
                       PlatformAdminRepository platformAdminRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuditService auditService) {
        this.shopUserRepository = shopUserRepository;
        this.shopRepository = shopRepository;
        this.platformAdminRepository = platformAdminRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    @Transactional
    public AuthResponse loginShopUser(LoginRequest request, String ipAddress) {
        ShopUser user = shopUserRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }
        if (!user.isActive()) {
            throw new BadCredentialsException("User account is disabled");
        }

        Shop shop = shopRepository.findById(user.getShopId())
                .orElseThrow(() -> new BadCredentialsException("Associated shop not found"));
        if (!"ACTIVE".equals(shop.getStatus())) {
            throw new BadCredentialsException("Shop account is " + shop.getStatus().toLowerCase());
        }

        user.setLastLoginAt(Instant.now());
        shopUserRepository.save(user);

        Set<String> permissions = user.getRole().getPermissions().stream()
                .map(ShopPermission::getCode)
                .collect(Collectors.toSet());

        PrintFlowPrincipal principal = new PrintFlowPrincipal(
                user.getId(),
                user.getShopId(),
                user.getEmail(),
                user.getFullName(),
                "SHOP_USER",
                user.getRole().getCode(),
                permissions
        );

        String token = jwtService.generateToken(principal);
        auditService.record(shop.getId(), "SHOP_USER", user.getId(), "LOGIN",
                "SHOP_USER", String.valueOf(user.getId()), null, ipAddress);

        return AuthResponse.from(token, jwtService.getExpirationMs(), principal);
    }

    @Transactional
    public AuthResponse loginPlatformAdmin(LoginRequest request, String ipAddress) {
        PlatformAdmin admin = platformAdminRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), admin.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }
        if (!admin.isActive()) {
            throw new BadCredentialsException("Admin account is disabled");
        }

        admin.setLastLoginAt(Instant.now());
        platformAdminRepository.save(admin);

        PrintFlowPrincipal principal = new PrintFlowPrincipal(
                admin.getId(),
                null,
                admin.getEmail(),
                admin.getFullName(),
                "PLATFORM_ADMIN",
                admin.getRoleLevel(),
                Set.of()
        );

        String token = jwtService.generateToken(principal);
        auditService.record(null, "PLATFORM_ADMIN", admin.getId(), "LOGIN",
                "PLATFORM_ADMIN", String.valueOf(admin.getId()), null, ipAddress);

        return AuthResponse.from(token, jwtService.getExpirationMs(), principal);
    }
}
