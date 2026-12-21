package com.printflow.queue;

import com.printflow.agent.PrintAgent;
import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.customer.QrSession;
import com.printflow.customer.QrSessionRepository;
import com.printflow.pricing.PricingService;
import com.printflow.printer.Printer;
import com.printflow.printer.PrinterRepository;
import com.printflow.printer.PrinterSelectionService;
import com.printflow.shop.ShopPaymentConfig;
import com.printflow.shop.ShopPaymentConfigRepository;
import com.printflow.shop.ShopSettings;
import com.printflow.shop.ShopSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class PrintQueueEngineService {

    private final QrSessionRepository qrSessionRepository;
    private final PrintJobRepository jobRepository;
    private final PrintJobFileRepository fileRepository;
    private final PrintJobSettingsRepository jobSettingsRepository;
    private final PrintQueueRepository queueRepository;
    private final PrintAttemptRepository attemptRepository;
    private final ShopSettingsRepository shopSettingsRepository;
    private final ShopPaymentConfigRepository paymentConfigRepository;
    private final PrinterRepository printerRepository;
    private final PrinterSelectionService printerSelectionService;
    private final PricingService pricingService;
    private final AuditService auditService;

    public PrintQueueEngineService(QrSessionRepository qrSessionRepository,
                                   PrintJobRepository jobRepository,
                                   PrintJobFileRepository fileRepository,
                                   PrintJobSettingsRepository jobSettingsRepository,
                                   PrintQueueRepository queueRepository,
                                   PrintAttemptRepository attemptRepository,
                                   ShopSettingsRepository shopSettingsRepository,
                                   ShopPaymentConfigRepository paymentConfigRepository,
                                   PrinterRepository printerRepository,
                                   PrinterSelectionService printerSelectionService,
                                   PricingService pricingService,
                                   AuditService auditService) {
        this.qrSessionRepository = qrSessionRepository;
        this.jobRepository = jobRepository;
        this.fileRepository = fileRepository;
        this.jobSettingsRepository = jobSettingsRepository;
        this.queueRepository = queueRepository;
        this.attemptRepository = attemptRepository;
        this.shopSettingsRepository = shopSettingsRepository;
        this.paymentConfigRepository = paymentConfigRepository;
        this.printerRepository = printerRepository;
        this.printerSelectionService = printerSelectionService;
        this.pricingService = pricingService;
        this.auditService = auditService;
    }

    public record ClaimedJobPayload(
            Long jobId,
            String jobCode,
            Long printerId,
            String printerSystemName,
            int attemptNumber,
            PrintJobSettings settings,
            List<ClaimedFile> files
    ) {}

    public record ClaimedFile(Long fileId, String originalFilename, String mimeType, int pageCount) {}

    @Transactional
    public PrintJob submitCustomerJob(String sessionToken, String customerNote) {
        QrSession session = qrSessionRepository.findBySessionToken(sessionToken)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        if (!"ACTIVE".equals(session.getStatus()) || session.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalStateException("Customer session has expired");
        }
        PrintJob job = jobRepository.findByQrSessionIdAndStatus(session.getId(), "UPLOADED")
                .orElseThrow(() -> new ResourceNotFoundException("No draft job found for this session"));

        List<PrintJobFile> files = fileRepository.findByJobIdAndShopIdAndDeletedAtIsNull(job.getId(), job.getShopId());
        if (files.isEmpty()) {
            throw new IllegalArgumentException("Upload at least one file before submitting");
        }
        PrintJobSettings jSettings = jobSettingsRepository.findByJobIdAndShopId(job.getId(), job.getShopId())
                .orElseThrow(() -> new IllegalArgumentException("Select print options and estimate price before submitting"));

        // Recompute price server-side — never trust frontend totals
        var selection = new PricingService.PrintOptionSelection(
                jSettings.getColorMode(), jSettings.getPaperSize(), jSettings.getCopies(),
                jSettings.getOrientation(), jSettings.getDuplexMode(), jSettings.getPageRangeMode(),
                jSettings.getCustomPageRange(), jSettings.getPagesPerSheet(), jSettings.getPrintQuality(),
                jSettings.isCollation()
        );
        var breakdown = pricingService.calculate(job.getShopId(), job.getTotalPages(), selection);
        job.setFinalAmount(breakdown.totalAmount());
        job.setEstimatedAmount(breakdown.totalAmount());
        job.setCustomerNote(customerNote);

        ShopSettings shopSettings = shopSettingsRepository.findByShopId(job.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found"));
        job.setAutoPrintSnapshot(shopSettings.isAutoPrintEnabled());

        boolean requirePayment = paymentConfigRepository.findByShopId(job.getShopId())
                .map(cfg -> cfg.isRequirePaymentBeforePrint() && !"DISABLED".equalsIgnoreCase(cfg.getPaymentMode()))
                .orElse(false);

        if (requirePayment && !"PAID".equalsIgnoreCase(job.getPaymentStatus())) {
            job.setPaymentStatus("PENDING");
            job.setStatus("AWAITING_PAYMENT");
            return jobRepository.save(job);
        }

        if (shopSettings.isAutoPrintEnabled() && !shopSettings.isManualApprovalRequired()) {
            enqueueJob(job, jSettings, shopSettings);
        } else {
            job.setStatus("PENDING_APPROVAL");
        }
        return jobRepository.save(job);
    }

    @Transactional
    public void advanceAfterPaymentVerified(PrintJob job) {
        ShopSettings shopSettings = shopSettingsRepository.findByShopId(job.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found"));
        PrintJobSettings jSettings = jobSettingsRepository.findByJobIdAndShopId(job.getId(), job.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Job settings not found"));

        if (shopSettings.isAutoPrintEnabled() && !shopSettings.isManualApprovalRequired()) {
            enqueueJob(job, jSettings, shopSettings);
        } else {
            job.setStatus("PENDING_APPROVAL");
        }
        jobRepository.save(job);
    }

    @Transactional
    public PrintJob approveJob(Long shopId, Long jobId, PrintFlowPrincipal principal, String ip) {
        PrintJob job = jobRepository.findByIdAndShopId(jobId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Print job not found"));
        if (!"PENDING_APPROVAL".equals(job.getStatus())) {
            throw new IllegalStateException("Job is not awaiting approval (current status: " + job.getStatus() + ")");
        }
        ShopSettings shopSettings = shopSettingsRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found"));
        PrintJobSettings jSettings = jobSettingsRepository.findByJobIdAndShopId(jobId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Job settings not found"));

        job.setApprovedByUserId(principal.userId());
        enqueueJob(job, jSettings, shopSettings);
        job = jobRepository.save(job);

        auditService.record(shopId, "SHOP_USER", principal.userId(), "JOB_APPROVED",
                "PRINT_JOB", String.valueOf(jobId), null, ip);
        return job;
    }

    @Transactional
    public PrintJob rejectJob(Long shopId, Long jobId, String reason, PrintFlowPrincipal principal, String ip) {
        PrintJob job = jobRepository.findByIdAndShopId(jobId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Print job not found"));
        if (!"PENDING_APPROVAL".equals(job.getStatus()) && !"QUEUED".equals(job.getStatus())) {
            throw new IllegalStateException("Cannot reject job in status: " + job.getStatus());
        }
        job.setStatus("REJECTED");
        job.setRejectionReason(reason);
        job = jobRepository.save(job);
        queueRepository.findByJobIdAndShopId(jobId, shopId).ifPresent(q -> {
            q.setQueueStatus("CANCELLED");
            queueRepository.save(q);
        });
        auditService.record(shopId, "SHOP_USER", principal.userId(), "JOB_REJECTED",
                "PRINT_JOB", String.valueOf(jobId), null, ip);
        return job;
    }

    @Transactional
    public PrintJob cancelJob(Long shopId, Long jobId, PrintFlowPrincipal principal, String ip) {
        PrintJob job = jobRepository.findByIdAndShopId(jobId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Print job not found"));
        if ("COMPLETED".equals(job.getStatus()) || "PRINTING".equals(job.getStatus())) {
            throw new IllegalStateException("Cannot cancel job in status: " + job.getStatus());
        }
        job.setStatus("CANCELLED");
        job = jobRepository.save(job);
        queueRepository.findByJobIdAndShopId(jobId, shopId).ifPresent(q -> {
            q.setQueueStatus("CANCELLED");
            queueRepository.save(q);
        });
        auditService.record(shopId, "SHOP_USER", principal.userId(), "JOB_CANCELLED",
                "PRINT_JOB", String.valueOf(jobId), null, ip);
        return job;
    }

    @Transactional
    public Optional<ClaimedJobPayload> claimNextJobForAgent(PrintAgent agent) {
        ShopSettings shopSettings = shopSettingsRepository.findByShopId(agent.getShopId()).orElse(null);
        if (shopSettings != null && shopSettings.isQueuePaused()) {
            return Optional.empty();
        }
        List<PrintQueueItem> queued = queueRepository
                .findByShopIdAndQueueStatusOrderByPriorityAscCreatedAtAsc(agent.getShopId(), "QUEUED");

        for (PrintQueueItem item : queued) {
            PrintJob job = jobRepository.findByIdAndShopId(item.getJobId(), agent.getShopId()).orElse(null);
            if (job == null) continue;
            PrintJobSettings jSettings = jobSettingsRepository.findByJobIdAndShopId(job.getId(), agent.getShopId()).orElse(null);
            if (jSettings == null) continue;

            Printer printer = null;
            if (item.getPrinterId() != null) {
                Printer assigned = printerRepository.findByIdAndShopId(item.getPrinterId(), agent.getShopId()).orElse(null);
                if (assigned != null && "IDLE".equalsIgnoreCase(assigned.getStatus())
                        && !queueRepository.existsByPrinterIdAndQueueStatus(assigned.getId(), "DISPATCHED")) {
                    printer = assigned;
                }
            }
            if (printer == null) {
                printer = printerSelectionService.selectBestAvailablePrinter(agent.getShopId(), jSettings).orElse(null);
            }
            if (printer == null) {
                continue;
            }
            // Only dispatch to an agent that owns this printer (or unassigned manual printers)
            if (printer.getAgentId() != null && !printer.getAgentId().equals(agent.getId())) {
                continue;
            }

            Instant now = Instant.now();
            int nextAttempt = item.getAttemptCount() + 1;
            item.setPrinterId(printer.getId());
            item.setQueueStatus("DISPATCHED");
            item.setLockedByAgentId(agent.getId());
            item.setLockedAt(now);
            item.setAttemptCount(nextAttempt);
            queueRepository.save(item);

            job.setAssignedPrinterId(printer.getId());
            job.setStatus("PRINTING");
            jobRepository.save(job);

            printer.setStatus("BUSY");
            printer.setLastStatusAt(now);
            printerRepository.save(printer);

            PrintAttempt attempt = new PrintAttempt();
            attempt.setShopId(agent.getShopId());
            attempt.setJobId(job.getId());
            attempt.setPrinterId(printer.getId());
            attempt.setAgentId(agent.getId());
            attempt.setAttemptNumber(nextAttempt);
            attempt.setOutcome("STARTED");
            attempt.setStartedAt(now);
            attemptRepository.save(attempt);

            List<ClaimedFile> files = fileRepository.findByJobIdAndShopIdAndDeletedAtIsNull(job.getId(), agent.getShopId())
                    .stream().map(f -> new ClaimedFile(f.getId(), f.getOriginalFilename(), f.getMimeType(), f.getPageCount()))
                    .toList();

            return Optional.of(new ClaimedJobPayload(
                    job.getId(), job.getJobCode(), printer.getId(), printer.getSystemName(),
                    nextAttempt, jSettings, files));
        }
        return Optional.empty();
    }

    @Transactional
    public PrintJob reportAgentOutcome(PrintAgent agent, Long jobId, String outcome,
                                       String spoolerJobId, String errorCode, String errorMessage) {
        PrintJob job = jobRepository.findByIdAndShopId(jobId, agent.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Print job not found"));
        PrintQueueItem item = queueRepository.findByJobIdAndShopId(jobId, agent.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Queue item not found"));
        if (!agent.getId().equals(item.getLockedByAgentId())) {
            throw new IllegalStateException("Job is not locked by this agent");
        }

        Instant now = Instant.now();
        String normalized = outcome == null ? "UNCERTAIN" : outcome.trim().toUpperCase();

        attemptRepository.findTopByJobIdAndShopIdOrderByAttemptNumberDesc(jobId, agent.getShopId())
                .ifPresent(att -> {
                    att.setOutcome(normalized);
                    att.setSpoolerJobId(spoolerJobId);
                    att.setErrorCode(errorCode);
                    att.setErrorMessage(errorMessage);
                    att.setFinishedAt(now);
                    attemptRepository.save(att);
                });

        // Release printer back to IDLE if assigned
        if (item.getPrinterId() != null) {
            printerRepository.findByIdAndShopId(item.getPrinterId(), agent.getShopId()).ifPresent(p -> {
                p.setStatus("IDLE");
                p.setLastErrorMessage(errorMessage);
                p.setLastStatusAt(now);
                printerRepository.save(p);
            });
        }

        item.setLockedByAgentId(null);
        item.setLockedAt(null);

        switch (normalized) {
            case "PRINTED" -> {
                item.setQueueStatus("COMPLETED");
                job.setStatus("COMPLETED");
                job.setCompletedAt(now);
            }
            case "FAILED_SAFE_TO_RETRY" -> {
                if (item.getAttemptCount() < item.getMaxAttempts()) {
                    item.setQueueStatus("QUEUED");
                    job.setStatus("QUEUED");
                } else {
                    item.setQueueStatus("FAILED");
                    job.setStatus("FAILED");
                }
            }
            default -> {
                // UNCERTAIN outcome: NEVER auto-requeue to prevent duplicate physical printing!
                item.setQueueStatus("UNCERTAIN_REVIEW");
                job.setStatus("UNCERTAIN_REVIEW");
            }
        }
        queueRepository.save(item);
        return jobRepository.save(job);
    }

    private void enqueueJob(PrintJob job, PrintJobSettings jSettings, ShopSettings shopSettings) {
        Optional<Printer> bestPrinter = printerSelectionService.selectBestAvailablePrinter(job.getShopId(), jSettings);
        PrintQueueItem item = queueRepository.findByJobIdAndShopId(job.getId(), job.getShopId())
                .orElseGet(() -> {
                    PrintQueueItem q = new PrintQueueItem();
                    q.setShopId(job.getShopId());
                    q.setJobId(job.getId());
                    return q;
                });
        item.setPrinterId(bestPrinter.map(Printer::getId).orElse(null));
        item.setQueueStatus("QUEUED");
        item.setPriority(bestPrinter.map(Printer::getPriority).orElse(10));
        item.setMaxAttempts(Math.max(1, shopSettings.getMaxRetryAttempts() + 1));
        queueRepository.save(item);

        job.setAssignedPrinterId(bestPrinter.map(Printer::getId).orElse(null));
        job.setStatus("QUEUED");
    }
}
