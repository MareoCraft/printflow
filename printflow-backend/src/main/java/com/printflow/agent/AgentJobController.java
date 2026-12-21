package com.printflow.agent;

import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.file.FileStorageService;
import com.printflow.queue.PrintJob;
import com.printflow.queue.PrintJobFile;
import com.printflow.queue.PrintJobFileRepository;
import com.printflow.queue.PrintQueueEngineService;
import com.printflow.queue.PrintQueueRepository;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/agent/jobs")
public class AgentJobController {

    private final AgentAuthService agentAuthService;
    private final PrintQueueEngineService engineService;
    private final PrintQueueRepository queueRepository;
    private final PrintJobFileRepository fileRepository;
    private final FileStorageService storageService;

    public AgentJobController(AgentAuthService agentAuthService,
                              PrintQueueEngineService engineService,
                              PrintQueueRepository queueRepository,
                              PrintJobFileRepository fileRepository,
                              FileStorageService storageService) {
        this.agentAuthService = agentAuthService;
        this.engineService = engineService;
        this.queueRepository = queueRepository;
        this.fileRepository = fileRepository;
        this.storageService = storageService;
    }

    public record ReportRequest(String outcome, String spoolerJobId, String errorCode, String errorMessage) {}

    @PostMapping("/claim")
    public ApiResponse<PrintQueueEngineService.ClaimedJobPayload> claimNext(
            @RequestHeader(value = "X-Agent-Code", required = false) String agentCode,
            @RequestHeader(value = "X-Agent-Api-Key", required = false) String apiKey) {
        PrintAgent agent = agentAuthService.authenticate(agentCode, apiKey);
        return ApiResponse.ok(engineService.claimNextJobForAgent(agent).orElse(null));
    }

    @GetMapping("/{jobId}/files/{fileId}")
    public ResponseEntity<byte[]> downloadJobFile(
            @RequestHeader(value = "X-Agent-Code", required = false) String agentCode,
            @RequestHeader(value = "X-Agent-Api-Key", required = false) String apiKey,
            @PathVariable Long jobId,
            @PathVariable Long fileId) {
        PrintAgent agent = agentAuthService.authenticate(agentCode, apiKey);
        var queueItem = queueRepository.findByJobIdAndShopId(jobId, agent.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Job not found"));
        if (!agent.getId().equals(queueItem.getLockedByAgentId())) {
            throw new IllegalStateException("File access denied — job not locked by this agent");
        }
        PrintJobFile file = fileRepository.findByIdAndJobIdAndShopIdAndDeletedAtIsNull(fileId, jobId, agent.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getMimeType()))
                .header("X-Content-Type-Options", "nosniff")
                .body(storageService.read(file.getStorageKey()));
    }

    @PostMapping("/{jobId}/report")
    public ApiResponse<PrintJob> report(
            @RequestHeader(value = "X-Agent-Code", required = false) String agentCode,
            @RequestHeader(value = "X-Agent-Api-Key", required = false) String apiKey,
            @PathVariable Long jobId,
            @RequestBody ReportRequest req) {
        PrintAgent agent = agentAuthService.authenticate(agentCode, apiKey);
        return ApiResponse.ok("Outcome recorded",
                engineService.reportAgentOutcome(agent, jobId, req.outcome(),
                        req.spoolerJobId(), req.errorCode(), req.errorMessage()));
    }
}
