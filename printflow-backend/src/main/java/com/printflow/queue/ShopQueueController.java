package com.printflow.queue;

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
public class ShopQueueController {

    private final PrintJobRepository jobRepository;
    private final PrintQueueRepository queueRepository;
    private final PrintAttemptRepository attemptRepository;
    private final PrintQueueEngineService engineService;
    private final TenantContextResolver tenantResolver;

    public ShopQueueController(PrintJobRepository jobRepository,
                               PrintQueueRepository queueRepository,
                               PrintAttemptRepository attemptRepository,
                               PrintQueueEngineService engineService,
                               TenantContextResolver tenantResolver) {
        this.jobRepository = jobRepository;
        this.queueRepository = queueRepository;
        this.attemptRepository = attemptRepository;
        this.engineService = engineService;
        this.tenantResolver = tenantResolver;
    }

    public record RejectRequest(String reason) {}

    @GetMapping("/jobs")
    public ApiResponse<List<PrintJob>> listJobs() {
        return ApiResponse.ok(jobRepository.findByShopIdOrderByCreatedAtDesc(tenantResolver.requireCurrentShopId()));
    }

    @PostMapping("/jobs/{jobId}/approve")
    @PreAuthorize("hasRole('SHOP_OWNER') or hasAuthority('PERM_APPROVE_JOBS')")
    public ApiResponse<PrintJob> approve(@PathVariable Long jobId,
                                         @AuthenticationPrincipal PrintFlowPrincipal principal,
                                         HttpServletRequest http) {
        return ApiResponse.ok("Job approved and queued",
                engineService.approveJob(tenantResolver.requireCurrentShopId(), jobId, principal, http.getRemoteAddr()));
    }

    @PostMapping("/jobs/{jobId}/reject")
    @PreAuthorize("hasRole('SHOP_OWNER') or hasAuthority('PERM_REJECT_JOBS')")
    public ApiResponse<PrintJob> reject(@PathVariable Long jobId,
                                        @RequestBody(required = false) RejectRequest req,
                                        @AuthenticationPrincipal PrintFlowPrincipal principal,
                                        HttpServletRequest http) {
        return ApiResponse.ok("Job rejected",
                engineService.rejectJob(tenantResolver.requireCurrentShopId(), jobId,
                        req != null ? req.reason() : null, principal, http.getRemoteAddr()));
    }

    @PostMapping("/jobs/{jobId}/cancel")
    @PreAuthorize("hasRole('SHOP_OWNER') or hasAuthority('PERM_MANAGE_QUEUE')")
    public ApiResponse<PrintJob> cancel(@PathVariable Long jobId,
                                        @AuthenticationPrincipal PrintFlowPrincipal principal,
                                        HttpServletRequest http) {
        return ApiResponse.ok("Job cancelled",
                engineService.cancelJob(tenantResolver.requireCurrentShopId(), jobId, principal, http.getRemoteAddr()));
    }

    @GetMapping("/jobs/{jobId}/attempts")
    public ApiResponse<List<PrintAttempt>> attempts(@PathVariable Long jobId) {
        return ApiResponse.ok(attemptRepository.findByJobIdAndShopIdOrderByAttemptNumberAsc(
                jobId, tenantResolver.requireCurrentShopId()));
    }

    @GetMapping("/queue")
    public ApiResponse<List<PrintQueueItem>> listQueue() {
        return ApiResponse.ok(queueRepository.findByShopIdOrderByPriorityAscCreatedAtAsc(
                tenantResolver.requireCurrentShopId()));
    }
}
