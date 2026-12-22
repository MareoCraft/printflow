package com.printflow.shop;

import com.printflow.audit.AuditService;
import com.printflow.auth.AuthResponse;
import com.printflow.auth.JwtService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.pricing.PriceRule;
import com.printflow.pricing.PriceRuleRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ShopRegistrationService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ShopRepository shopRepository;
    private final ShopLocationRepository shopLocationRepository;
    private final ShopPermissionRepository shopPermissionRepository;
    private final ShopRoleRepository shopRoleRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopSettingsRepository shopSettingsRepository;
    private final ShopPrintSettingsRepository shopPrintSettingsRepository;
    private final ShopPaymentConfigRepository shopPaymentConfigRepository;
    private final PriceRuleRepository priceRuleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;

    public ShopRegistrationService(ShopRepository shopRepository,
                                   ShopLocationRepository shopLocationRepository,
                                   ShopPermissionRepository shopPermissionRepository,
                                   ShopRoleRepository shopRoleRepository,
                                   ShopUserRepository shopUserRepository,
                                   ShopSettingsRepository shopSettingsRepository,
                                   ShopPrintSettingsRepository shopPrintSettingsRepository,
                                   ShopPaymentConfigRepository shopPaymentConfigRepository,
                                   PriceRuleRepository priceRuleRepository,
                                   PasswordEncoder passwordEncoder,
                                   JwtService jwtService,
                                   AuditService auditService) {
        this.shopRepository = shopRepository;
        this.shopLocationRepository = shopLocationRepository;
        this.shopPermissionRepository = shopPermissionRepository;
        this.shopRoleRepository = shopRoleRepository;
        this.shopUserRepository = shopUserRepository;
        this.shopSettingsRepository = shopSettingsRepository;
        this.shopPrintSettingsRepository = shopPrintSettingsRepository;
        this.shopPaymentConfigRepository = shopPaymentConfigRepository;
        this.priceRuleRepository = priceRuleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    public record RegistrationResult(
            Long shopId,
            String shopCode,
            String qrToken,
            String status,
            AuthResponse auth
    ) {}

    @Transactional
    public RegistrationResult register(ShopRegistrationRequest request, String ipAddress) {
        if (!request.password().equals(request.confirmPassword())) {
            throw new IllegalArgumentException("Password and confirm password do not match");
        }
        String email = request.email().trim().toLowerCase();
        if (shopRepository.existsByEmailIgnoreCase(email) || shopUserRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("An account with this email already exists");
        }

        // 1. Create active shop with unique code and QR token (no Super Admin approval required)
        Shop shop = new Shop();
        shop.setShopCode(generateUniqueShopCode());
        shop.setName(request.shopName().trim());
        shop.setOwnerName(request.ownerName().trim());
        shop.setEmail(email);
        shop.setMobile(request.mobile().trim());
        shop.setAddress(request.address().trim());
        shop.setCity(request.city().trim());
        shop.setState(request.state().trim());
        shop.setCountry(request.country().trim());
        shop.setQrToken("QR-" + UUID.randomUUID().toString().replace("-", ""));
        shop.setStatus("ACTIVE");
        shop.setSubscriptionStatus("NONE");
        shop = shopRepository.save(shop);

        // 2. Single primary location for v1
        ShopLocation location = new ShopLocation();
        location.setShopId(shop.getId());
        location.setLocationName("Main Location");
        location.setAddress(shop.getAddress());
        location.setCity(shop.getCity());
        location.setState(shop.getState());
        location.setCountry(shop.getCountry());
        location.setPrimary(true);
        location.setActive(true);
        shopLocationRepository.save(location);

        // 3. Create shop roles with permissions
        List<ShopPermission> allPermissions = shopPermissionRepository.findAll();
        ShopRole ownerRole = new ShopRole();
        ownerRole.setShopId(shop.getId());
        ownerRole.setCode("SHOP_OWNER");
        ownerRole.setName("Shop Owner / Admin");
        ownerRole.setSystemRole(true);
        ownerRole.setPermissions(new HashSet<>(allPermissions));
        ownerRole = shopRoleRepository.save(ownerRole);

        List<ShopPermission> defaultStaffPerms = shopPermissionRepository.findByCodeIn(
                List.of("VIEW_JOBS", "APPROVE_JOBS", "REJECT_JOBS", "COLLECT_PAYMENTS", "MONITOR_PRINTERS"));
        ShopRole staffRole = new ShopRole();
        staffRole.setShopId(shop.getId());
        staffRole.setCode("SHOP_STAFF");
        staffRole.setName("Shop Staff");
        staffRole.setSystemRole(true);
        staffRole.setPermissions(new HashSet<>(defaultStaffPerms));
        shopRoleRepository.save(staffRole);

        // 4. Create owner user account
        ShopUser owner = new ShopUser();
        owner.setShopId(shop.getId());
        owner.setRole(ownerRole);
        owner.setEmail(email);
        owner.setPasswordHash(passwordEncoder.encode(request.password()));
        owner.setFullName(shop.getOwnerName());
        owner.setMobile(shop.getMobile());
        owner.setUserType("OWNER");
        owner.setActive(true);
        owner = shopUserRepository.save(owner);

        // 5. Default shop settings
        ShopSettings settings = new ShopSettings();
        settings.setShopId(shop.getId());
        shopSettingsRepository.save(settings);

        // 6. Default printing settings
        ShopPrintSettings printSettings = new ShopPrintSettings();
        printSettings.setShopId(shop.getId());
        shopPrintSettingsRepository.save(printSettings);

        // 7. Default payment config (disabled until shop admin configures)
        ShopPaymentConfig paymentConfig = new ShopPaymentConfig();
        paymentConfig.setShopId(shop.getId());
        paymentConfig.setPaymentMode("DISABLED");
        shopPaymentConfigRepository.save(paymentConfig);

        // 8. Default editable pricing rules (never hardcoded at runtime; stored per shop in DB)
        createDefaultPriceRule(shop.getId(), "A4 B&W Single-Sided", "BW", "A4", "SINGLE_SIDED", "NORMAL", "2.00");
        createDefaultPriceRule(shop.getId(), "A4 B&W Double-Sided", "BW", "A4", "DOUBLE_SIDED", "NORMAL", "1.50");
        createDefaultPriceRule(shop.getId(), "A4 Color Single-Sided", "COLOR", "A4", "SINGLE_SIDED", "NORMAL", "10.00");
        createDefaultPriceRule(shop.getId(), "A4 Color Double-Sided", "COLOR", "A4", "DOUBLE_SIDED", "NORMAL", "8.00");
        createDefaultPriceRule(shop.getId(), "A3 B&W Single-Sided", "BW", "A3", "SINGLE_SIDED", "NORMAL", "4.00");
        createDefaultPriceRule(shop.getId(), "A3 Color Single-Sided", "COLOR", "A3", "SINGLE_SIDED", "NORMAL", "20.00");
        createDefaultPriceRule(shop.getId(), "A5 B&W Single-Sided", "BW", "A5", "SINGLE_SIDED", "NORMAL", "1.50");
        createDefaultPriceRule(shop.getId(), "A5 Color Single-Sided", "COLOR", "A5", "SINGLE_SIDED", "NORMAL", "7.00");
        createDefaultPriceRule(shop.getId(), "Letter B&W Single-Sided", "BW", "LETTER", "SINGLE_SIDED", "NORMAL", "2.00");
        createDefaultPriceRule(shop.getId(), "Letter Color Single-Sided", "COLOR", "LETTER", "SINGLE_SIDED", "NORMAL", "10.00");
        createDefaultPriceRule(shop.getId(), "Legal B&W Single-Sided", "BW", "LEGAL", "SINGLE_SIDED", "NORMAL", "3.00");
        createDefaultPriceRule(shop.getId(), "Legal Color Single-Sided", "COLOR", "LEGAL", "SINGLE_SIDED", "NORMAL", "12.00");

        // 9. Audit log
        auditService.record(shop.getId(), "SHOP_USER", owner.getId(), "SHOP_REGISTERED",
                "SHOP", String.valueOf(shop.getId()),
                "{\"shopCode\":\"" + shop.getShopCode() + "\"}", ipAddress);

        // 10. Issue JWT so owner goes straight to dashboard
        Set<String> permCodes = allPermissions.stream().map(ShopPermission::getCode).collect(Collectors.toSet());
        PrintFlowPrincipal principal = new PrintFlowPrincipal(
                owner.getId(), shop.getId(), owner.getEmail(), owner.getFullName(),
                "SHOP_USER", ownerRole.getCode(), permCodes);
        String token = jwtService.generateToken(principal);

        return new RegistrationResult(
                shop.getId(),
                shop.getShopCode(),
                shop.getQrToken(),
                shop.getStatus(),
                AuthResponse.from(token, jwtService.getExpirationMs(), principal)
        );
    }

    private void createDefaultPriceRule(Long shopId, String name, String color, String paper,
                                        String duplex, String quality, String price) {
        PriceRule rule = new PriceRule();
        rule.setShopId(shopId);
        rule.setRuleName(name);
        rule.setColorMode(color);
        rule.setPaperSize(paper);
        rule.setDuplexMode(duplex);
        rule.setPrintQuality(quality);
        rule.setPricePerPage(new BigDecimal(price));
        rule.setAdditionalCharge(BigDecimal.ZERO);
        rule.setActive(true);
        priceRuleRepository.save(rule);
    }

    private String generateUniqueShopCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder("PF-");
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!shopRepository.existsByShopCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate unique shop code");
    }
}
