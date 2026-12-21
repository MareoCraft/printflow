package com.printflow.customer;

import com.printflow.common.ApiResponse;
import com.printflow.queue.PrintJob;
import com.printflow.queue.PrintQueueEngineService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/public/sessions/{sessionToken}")
public class CustomerSubmitController {

    private final PrintQueueEngineService engineService;

    public CustomerSubmitController(PrintQueueEngineService engineService) {
        this.engineService = engineService;
    }

    public record SubmitRequest(String customerNote) {}

    @PostMapping("/submit")
    public ApiResponse<Map<String, Object>> submit(
            @PathVariable String sessionToken,
            @RequestBody(required = false) SubmitRequest req) {
        PrintJob job = engineService.submitCustomerJob(sessionToken, req != null ? req.customerNote() : null);
        return ApiResponse.ok("Print job submitted", Map.of(
                "jobCode", job.getJobCode(),
                "status", job.getStatus(),
                "paymentStatus", job.getPaymentStatus(),
                "finalAmount", job.getFinalAmount(),
                "assignedPrinterId", job.getAssignedPrinterId() != null ? job.getAssignedPrinterId() : 0
        ));
    }
}
