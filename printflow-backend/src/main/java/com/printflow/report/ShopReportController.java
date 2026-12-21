package com.printflow.report;

import com.printflow.common.ApiResponse;
import com.printflow.payment.Payment;
import com.printflow.payment.PaymentRepository;
import com.printflow.printer.Printer;
import com.printflow.printer.PrinterRepository;
import com.printflow.queue.PrintJob;
import com.printflow.queue.PrintJobRepository;
import com.printflow.tenant.TenantContextResolver;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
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
        List<PrintJob> jobs = jobRepository.findByShopIdOrderByCreatedAtDesc(shopId);
        List<Payment> payments = paymentRepository.findByShopIdOrderByCreatedAtDesc(shopId);
        List<Printer> printers = printerRepository.findByShopIdOrderByPriorityAscIdAsc(shopId);

        long completed = jobs.stream().filter(j -> "COMPLETED".equals(j.getStatus())).count();
        long pendingApproval = jobs.stream().filter(j -> "PENDING_APPROVAL".equals(j.getStatus())).count();
        long awaitingPayment = jobs.stream().filter(j -> "AWAITING_PAYMENT".equals(j.getStatus())).count();
        long queued = jobs.stream().filter(j -> "QUEUED".equals(j.getStatus())).count();
        long uncertain = jobs.stream().filter(j -> "UNCERTAIN_REVIEW".equals(j.getStatus())).count();

        BigDecimal totalRevenue = payments.stream()
                .filter(p -> "PAID".equals(p.getStatus()))
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long printersIdle = printers.stream().filter(p -> "IDLE".equals(p.getStatus())).count();
        long printersBusy = printers.stream().filter(p -> "BUSY".equals(p.getStatus())).count();

        return ApiResponse.ok(Map.ofEntries(
                Map.entry("totalJobs", jobs.size()),
                Map.entry("completedJobs", completed),
                Map.entry("pendingApprovalJobs", pendingApproval),
                Map.entry("awaitingPaymentJobs", awaitingPayment),
                Map.entry("queuedJobs", queued),
                Map.entry("uncertainJobs", uncertain),
                Map.entry("totalRevenue", totalRevenue),
                Map.entry("totalPrinters", printers.size()),
                Map.entry("idlePrinters", printersIdle),
                Map.entry("busyPrinters", printersBusy)
        ));
    }

    @GetMapping("/revenue-by-method")
    @PreAuthorize("hasRole('SHOP_OWNER') or hasAuthority('PERM_VIEW_REPORTS')")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, BigDecimal>> revenueByMethod() {
        Long shopId = tenantResolver.requireCurrentShopId();
        List<Payment> payments = paymentRepository.findByShopIdOrderByCreatedAtDesc(shopId);
        Map<String, BigDecimal> byMethod = new java.util.LinkedHashMap<>();
        byMethod.put("CASH", BigDecimal.ZERO);
        byMethod.put("UPI_QR", BigDecimal.ZERO);
        byMethod.put("ONLINE", BigDecimal.ZERO);
        for (Payment p : payments) {
            if ("PAID".equals(p.getStatus())) {
                byMethod.merge(p.getPaymentMethod(), p.getAmount(), BigDecimal::add);
            }
        }
        return ApiResponse.ok(byMethod);
    }
}
