package com.printflow.platform;

import com.printflow.audit.AuditLog;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import com.printflow.shop.ShopService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/platform")
public class PlatformController {

    private final PlatformService platformService;

    public PlatformController(PlatformService platformService) {
        this.platformService = platformService;
    }

    @GetMapping("/shops")
    public ApiResponse<Page<ShopService.ShopDto>> listShops(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(platformService.listShops(page, size));
    }

    @GetMapping("/shops/{shopId}")
    public ApiResponse<ShopService.ShopDto> getShop(
            @PathVariable Long shopId,
            @AuthenticationPrincipal PrintFlowPrincipal admin,
            HttpServletRequest http) {
        return ApiResponse.ok(platformService.getShopDetails(shopId, admin, http.getRemoteAddr()));
    }

    @PostMapping("/shops/{shopId}/suspend")
    public ApiResponse<ShopService.ShopDto> suspendShop(
            @PathVariable Long shopId,
            @AuthenticationPrincipal PrintFlowPrincipal admin,
            HttpServletRequest http) {
        return ApiResponse.ok("Shop suspended", platformService.suspendShop(shopId, admin, http.getRemoteAddr()));
    }

    @PostMapping("/shops/{shopId}/reactivate")
    public ApiResponse<ShopService.ShopDto> reactivateShop(
            @PathVariable Long shopId,
            @AuthenticationPrincipal PrintFlowPrincipal admin,
            HttpServletRequest http) {
        return ApiResponse.ok("Shop reactivated", platformService.reactivateShop(shopId, admin, http.getRemoteAddr()));
    }

    @GetMapping("/stats")
    public ApiResponse<PlatformService.PlatformStats> stats() {
        return ApiResponse.ok(platformService.getStats());
    }

    @GetMapping("/audit-logs")
    public ApiResponse<Page<AuditLog>> auditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(platformService.getAuditLogs(page, size));
    }
}
