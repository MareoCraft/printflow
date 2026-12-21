package com.printflow.payment;

import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import com.printflow.tenant.TenantContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shops/me")
public class ShopPaymentController {

    private final PaymentService paymentService;
    private final PaymentRepository paymentRepository;
    private final TenantContextResolver tenantResolver;

    public ShopPaymentController(PaymentService paymentService,
                                 PaymentRepository paymentRepository,
                                 TenantContextResolver tenantResolver) {
        this.paymentService = paymentService;
        this.paymentRepository = paymentRepository;
        this.tenantResolver = tenantResolver;
    }

    public record CollectOfflineRequest(String method, String idempotencyKey) {}

    @GetMapping("/payment-config")
    public ApiResponse<PaymentService.PaymentConfigDto> getConfig() {
        return ApiResponse.ok(paymentService.getConfig(tenantResolver.requireCurrentShopId()));
    }

    @PutMapping("/payment-config")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<PaymentService.PaymentConfigDto> updateConfig(
            @RequestBody PaymentService.UpdatePaymentConfigRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        return ApiResponse.ok("Payment configuration updated",
                paymentService.updateConfig(tenantResolver.requireCurrentShopId(), req, principal, http.getRemoteAddr()));
    }

    @GetMapping("/payments")
    public ApiResponse<List<Payment>> listPayments() {
        return ApiResponse.ok(paymentRepository.findByShopIdOrderByCreatedAtDesc(tenantResolver.requireCurrentShopId()));
    }

    @PostMapping("/jobs/{jobId}/payments/collect")
    @PreAuthorize("hasRole('SHOP_OWNER') or hasAuthority('PERM_COLLECT_PAYMENTS')")
    public ApiResponse<Payment> collectOffline(
            @PathVariable Long jobId,
            @RequestBody CollectOfflineRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        return ApiResponse.ok("Payment recorded",
                paymentService.collectOfflinePayment(
                        tenantResolver.requireCurrentShopId(), jobId,
                        req.method(), req.idempotencyKey(), principal, http.getRemoteAddr()));
    }
}
