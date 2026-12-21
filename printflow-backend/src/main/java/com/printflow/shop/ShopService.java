package com.printflow.shop;

import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.tenant.TenantContextResolver;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ShopService {

    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopRoleRepository shopRoleRepository;
    private final ShopPermissionRepository shopPermissionRepository;
    private final TenantContextResolver tenantResolver;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public ShopService(ShopRepository shopRepository,
                       ShopUserRepository shopUserRepository,
                       ShopRoleRepository shopRoleRepository,
                       ShopPermissionRepository shopPermissionRepository,
                       TenantContextResolver tenantResolver,
                       PasswordEncoder passwordEncoder,
                       AuditService auditService) {
        this.shopRepository = shopRepository;
        this.shopUserRepository = shopUserRepository;
        this.shopRoleRepository = shopRoleRepository;
        this.shopPermissionRepository = shopPermissionRepository;
        this.tenantResolver = tenantResolver;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public record ShopDto(
            Long id,
            String shopCode,
            String name,
            String ownerName,
            String email,
            String mobile,
            String address,
            String city,
            String state,
            String country,
            String qrToken,
            String status,
            String subscriptionStatus
    ) {
        public static ShopDto from(Shop s) {
            return new ShopDto(
                    s.getId(), s.getShopCode(), s.getName(), s.getOwnerName(),
                    s.getEmail(), s.getMobile(), s.getAddress(), s.getCity(),
                    s.getState(), s.getCountry(), s.getQrToken(), s.getStatus(),
                    s.getSubscriptionStatus()
            );
        }
    }

    public record UpdateShopProfileRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 150) String ownerName,
            @NotBlank @Size(max = 30) String mobile,
            @NotBlank @Size(max = 500) String address,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 100) String country
    ) {}

    public record CreateStaffRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 191) String email,
            @Size(max = 30) String mobile,
            @NotBlank @Size(min = 8, max = 100) String password,
            String roleCode
    ) {}

    public record StaffDto(
            Long id,
            Long shopId,
            String fullName,
            String email,
            String mobile,
            String userType,
            String roleCode,
            boolean active,
            Set<String> permissions
    ) {
        public static StaffDto from(ShopUser u) {
            Set<String> perms = u.getRole().getPermissions().stream()
                    .map(ShopPermission::getCode)
                    .collect(Collectors.toSet());
            return new StaffDto(u.getId(), u.getShopId(), u.getFullName(), u.getEmail(),
                    u.getMobile(), u.getUserType(), u.getRole().getCode(), u.isActive(), perms);
        }
    }

    public record RoleDto(Long id, String code, String name, boolean systemRole, Set<String> permissions) {}

    @Transactional(readOnly = true)
    public ShopDto getCurrentShop() {
        Long shopId = tenantResolver.requireCurrentShopId();
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        return ShopDto.from(shop);
    }

    @Transactional
    public ShopDto updateCurrentShop(UpdateShopProfileRequest request, PrintFlowPrincipal principal, String ip) {
        Long shopId = tenantResolver.requireCurrentShopId();
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        shop.setName(request.name().trim());
        shop.setOwnerName(request.ownerName().trim());
        shop.setMobile(request.mobile().trim());
        shop.setAddress(request.address().trim());
        shop.setCity(request.city().trim());
        shop.setState(request.state().trim());
        shop.setCountry(request.country().trim());
        shop = shopRepository.save(shop);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "SHOP_PROFILE_UPDATED",
                "SHOP", String.valueOf(shopId), null, ip);
        return ShopDto.from(shop);
    }

    @Transactional(readOnly = true)
    public List<StaffDto> listStaff() {
        Long shopId = tenantResolver.requireCurrentShopId();
        return shopUserRepository.findByShopId(shopId).stream()
                .map(StaffDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public StaffDto getStaffMember(Long staffId) {
        Long shopId = tenantResolver.requireCurrentShopId();
        ShopUser user = shopUserRepository.findByIdAndShopId(staffId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        return StaffDto.from(user);
    }

    @Transactional
    public StaffDto createStaff(CreateStaffRequest request, PrintFlowPrincipal principal, String ip) {
        Long shopId = tenantResolver.requireCurrentShopId();
        String email = request.email().trim().toLowerCase();
        if (shopUserRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("A user with this email already exists");
        }
        String roleCode = (request.roleCode() == null || request.roleCode().isBlank())
                ? "SHOP_STAFF" : request.roleCode().trim().toUpperCase();
        ShopRole role = shopRoleRepository.findByShopIdAndCode(shopId, roleCode)
                .orElseThrow(() -> new IllegalArgumentException("Role not found for this shop: " + roleCode));

        ShopUser user = new ShopUser();
        user.setShopId(shopId);
        user.setRole(role);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setMobile(request.mobile() != null ? request.mobile().trim() : null);
        user.setUserType("SHOP_OWNER".equals(roleCode) ? "OWNER" : "STAFF");
        user.setActive(true);
        user = shopUserRepository.save(user);

        auditService.record(shopId, "SHOP_USER", principal.userId(), "STAFF_CREATED",
                "SHOP_USER", String.valueOf(user.getId()),
                "{\"roleCode\":\"" + roleCode + "\"}", ip);
        return StaffDto.from(user);
    }

    @Transactional(readOnly = true)
    public List<RoleDto> listRoles() {
        Long shopId = tenantResolver.requireCurrentShopId();
        return shopRoleRepository.findByShopId(shopId).stream()
                .map(r -> new RoleDto(
                        r.getId(), r.getCode(), r.getName(), r.isSystemRole(),
                        r.getPermissions().stream().map(ShopPermission::getCode).collect(Collectors.toSet())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ShopPermission> listAllPermissions() {
        return shopPermissionRepository.findAll();
    }
}
