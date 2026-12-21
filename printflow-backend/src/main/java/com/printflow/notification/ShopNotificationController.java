package com.printflow.notification;

import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.tenant.TenantContextResolver;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/shops/me/notifications")
public class ShopNotificationController {

    private final NotificationRepository repository;
    private final TenantContextResolver tenantResolver;

    public ShopNotificationController(NotificationRepository repository, TenantContextResolver tenantResolver) {
        this.repository = repository;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> list() {
        Long shopId = tenantResolver.requireCurrentShopId();
        List<Notification> items = repository.findTop50ByShopIdOrderByCreatedAtDesc(shopId);
        long unread = repository.countByShopIdAndReadFalse(shopId);
        return ApiResponse.ok(Map.of("unreadCount", unread, "items", items));
    }

    @PostMapping("/{notificationId}/read")
    @Transactional
    public ApiResponse<Notification> markRead(@PathVariable Long notificationId) {
        Long shopId = tenantResolver.requireCurrentShopId();
        Notification n = repository.findByIdAndShopId(notificationId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        n.setRead(true);
        return ApiResponse.ok(repository.save(n));
    }
}
