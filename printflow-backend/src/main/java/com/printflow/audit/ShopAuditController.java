package com.printflow.audit;

import com.printflow.common.ApiResponse;
import com.printflow.tenant.TenantContextResolver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Strictly tenant-scoped audit log viewer for Shop Owners.
 */
@RestController
@RequestMapping("/api/v1/shops/me/audit-logs")
public class ShopAuditController {

    private final AuditLogRepository auditLogRepository;
    private final TenantContextResolver tenantResolver;

    public ShopAuditController(AuditLogRepository auditLogRepository,
                               TenantContextResolver tenantResolver) {
        this.auditLogRepository = auditLogRepository;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional(readOnly = true)
    public ApiResponse<Page<AuditLog>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long shopId = tenantResolver.requireCurrentShopId();
        return ApiResponse.ok(auditLogRepository.findByShopIdOrderByCreatedAtDesc(
                shopId, PageRequest.of(page, Math.min(size, 100))));
    }
}
