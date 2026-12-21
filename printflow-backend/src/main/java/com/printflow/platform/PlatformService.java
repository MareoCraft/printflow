package com.printflow.platform;

import com.printflow.audit.AuditLog;
import com.printflow.audit.AuditLogRepository;
import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.shop.Shop;
import com.printflow.shop.ShopRepository;
import com.printflow.shop.ShopService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformService {

    private final ShopRepository shopRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;

    public PlatformService(ShopRepository shopRepository,
                           AuditLogRepository auditLogRepository,
                           AuditService auditService) {
        this.shopRepository = shopRepository;
        this.auditLogRepository = auditLogRepository;
        this.auditService = auditService;
    }

    public record PlatformStats(long totalShops, long activeShops, long suspendedShops) {}

    @Transactional(readOnly = true)
    public Page<ShopService.ShopDto> listShops(int page, int size) {
        return shopRepository.findAll(PageRequest.of(page, Math.min(size, 100)))
                .map(ShopService.ShopDto::from);
    }

    @Transactional
    public ShopService.ShopDto getShopDetails(Long shopId, PrintFlowPrincipal admin, String ip) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        auditService.record(shopId, "PLATFORM_ADMIN", admin.userId(), "PLATFORM_VIEW_SHOP",
                "SHOP", String.valueOf(shopId), null, ip);
        return ShopService.ShopDto.from(shop);
    }

    @Transactional
    public ShopService.ShopDto suspendShop(Long shopId, PrintFlowPrincipal admin, String ip) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        shop.setStatus("SUSPENDED");
        shop = shopRepository.save(shop);
        auditService.record(shopId, "PLATFORM_ADMIN", admin.userId(), "SHOP_SUSPENDED",
                "SHOP", String.valueOf(shopId), null, ip);
        return ShopService.ShopDto.from(shop);
    }

    @Transactional
    public ShopService.ShopDto reactivateShop(Long shopId, PrintFlowPrincipal admin, String ip) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        shop.setStatus("ACTIVE");
        shop = shopRepository.save(shop);
        auditService.record(shopId, "PLATFORM_ADMIN", admin.userId(), "SHOP_REACTIVATED",
                "SHOP", String.valueOf(shopId), null, ip);
        return ShopService.ShopDto.from(shop);
    }

    @Transactional(readOnly = true)
    public PlatformStats getStats() {
        long total = shopRepository.count();
        long active = shopRepository.countByStatus("ACTIVE");
        long suspended = shopRepository.countByStatus("SUSPENDED");
        return new PlatformStats(total, active, suspended);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> getAuditLogs(int page, int size) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, Math.min(size, 100)));
    }
}
