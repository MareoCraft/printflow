package com.printflow.report;

import com.printflow.common.ApiResponse;
import com.printflow.payment.PaymentRepository;
import com.printflow.printer.PrinterRepository;
import com.printflow.queue.PrintJobRepository;
import com.printflow.tenant.TenantContextResolver;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/shops/me/reports")
public class ShopReportController {

    private final PrintJobRepository jobRepository;
    private final PaymentRepository paymentRepository;
    private final PrinterRepository printerRepository;
    private final TenantContextResolver tenantResolver;

    public ShopReportController(PrintJobRepository jobRepository,
                                PaymentRepository paymentRepository,
                                PrinterRepository printerRepository,
                                TenantContextResolver tenantResolver) {
        this.jobRepository = jobRepository;
        this.paymentRepository = paymentRepository;
        this.printerRepository = printerRepository;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('SHOP_OWNER') or hasAuthority('PERM_VIEW_REPORTS')")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> summary() {
        Long shopId = tenantResolver.requireCurrentShopId();
        // Fast SQL aggregate counts/sums — avoids loading entire tables into JVM memory
        long totalJobs = jobRepository.countByShopId(shopId);
        long completed = jobRepository.countByShopIdAndStatus(shopId, "COMPLETED");
        long pendingApproval = jobRepository.countByShopIdAndStatus(shopId, "PENDING_APPROVAL");
        long awaitingPayment = jobRepository.countByShopIdAndStatus(shopId, "AWAITING_PAYMENT");
        long queued = jobRepository.countByShopIdAndStatus(shopId, "QUEUED");
        long uncertain = jobRepository.countByShopIdAndStatus(shopId, "UNCERTAIN_REVIEW");
        BigDecimal totalRevenue = paymentRepository.sumPaidAmountByShopId(shopId);
        long totalPrinters = printerRepository.countByShopId(shopId);
        long printersIdle = printerRepository.countByShopIdAndStatus(shopId, "IDLE");
        long printersBusy = printerRepository.countByShopIdAndStatus(shopId, "BUSY");

        return ApiResponse.ok(Map.ofEntries(
                Map.entry("totalJobs", totalJobs),
                Map.entry("completedJobs", completed),
                Map.entry("pendingApprovalJobs", pendingApproval),
                Map.entry("awaitingPaymentJobs", awaitingPayment),
                Map.entry("queuedJobs", queued),
                Map.entry("uncertainJobs", uncertain),
                Map.entry("totalRevenue", totalRevenue != null ? totalRevenue : BigDecimal.ZERO),
                Map.entry("totalPrinters", totalPrinters),
                Map.entry("idlePrinters", printersIdle),
                Map.entry("busyPrinters", printersBusy)
        ));
    }

    @GetMapping("/revenue-by-method")
    @PreAuthorize("hasRole('SHOP_OWNER') or hasAuthority('PERM_VIEW_REPORTS')")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, BigDecimal>> revenueByMethod() {
        Long shopId = tenantResolver.requireCurrentShopId();
        Map<String, BigDecimal> byMethod = new LinkedHashMap<>();
        byMethod.put("CASH", BigDecimal.ZERO);
        byMethod.put("UPI_QR", BigDecimal.ZERO);
        byMethod.put("ONLINE", BigDecimal.ZERO);
        for (Object[] row : paymentRepository.sumPaidAmountGroupedByMethod(shopId)) {
            if (row[0] != null && row[1] instanceof BigDecimal sum) {
                byMethod.put(row[0].toString(), sum);
            }
        }
        return ApiResponse.ok(byMethod);
    }
}
