package com.printflow.customer;

import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.shop.Shop;
import com.printflow.shop.ShopRepository;
import com.printflow.tenant.TenantContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shops/me/qr")
public class ShopQrController {

    private final ShopRepository shopRepository;
    private final TenantContextResolver tenantResolver;
    private final QrCodeService qrCodeService;
    private final AuditService auditService;
    private final String frontendBaseUrl;

    public ShopQrController(ShopRepository shopRepository,
                            TenantContextResolver tenantResolver,
                            QrCodeService qrCodeService,
                            AuditService auditService,
                            @Value("${printflow.frontend.base-url:http://localhost:8080}") String frontendBaseUrl) {
        this.shopRepository = shopRepository;
        this.tenantResolver = tenantResolver;
        this.qrCodeService = qrCodeService;
        this.auditService = auditService;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @GetMapping
    public ApiResponse<Map<String, String>> getQrInfo() {
        Long shopId = tenantResolver.requireCurrentShopId();
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        String uploadUrl = frontendBaseUrl + "/customer/upload.html?qr=" + shop.getQrToken();
        return ApiResponse.ok(Map.of(
                "shopCode", shop.getShopCode(),
                "qrToken", shop.getQrToken(),
                "uploadUrl", uploadUrl
        ));
    }

    @GetMapping(value = "/image", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> getQrImage(@RequestParam(defaultValue = "320") int size) {
        Long shopId = tenantResolver.requireCurrentShopId();
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        String uploadUrl = frontendBaseUrl + "/customer/upload.html?qr=" + shop.getQrToken();
        byte[] png = qrCodeService.generatePngQr(uploadUrl, size, size);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header("X-Content-Type-Options", "nosniff")
                .body(png);
    }

    @PostMapping("/regenerate")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<Map<String, String>> regenerate(@AuthenticationPrincipal PrintFlowPrincipal principal,
                                                       HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        String newToken = "QR-" + UUID.randomUUID().toString().replace("-", "");
        shop.setQrToken(newToken);
        shopRepository.save(shop);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "QR_TOKEN_REGENERATED",
                "SHOP", String.valueOf(shopId), null, http.getRemoteAddr());
        String uploadUrl = frontendBaseUrl + "/customer/upload.html?qr=" + newToken;
        return ApiResponse.ok("QR code regenerated", Map.of(
                "shopCode", shop.getShopCode(),
                "qrToken", newToken,
                "uploadUrl", uploadUrl
        ));
    }
}
