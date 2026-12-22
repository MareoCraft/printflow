package com.printflow.customer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.pricing.PricingService;
import com.printflow.queue.PrintJob;
import com.printflow.queue.PrintJobRepository;
import com.printflow.queue.PrintJobSettings;
import com.printflow.queue.PrintJobSettingsRepository;
import com.printflow.shop.ShopPrintSettings;
import com.printflow.shop.ShopPrintSettingsRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/public/sessions/{sessionToken}")
public class CustomerEstimateController {

    private final QrSessionRepository qrSessionRepository;
    private final PrintJobRepository printJobRepository;
    private final PrintJobSettingsRepository jobSettingsRepository;
    private final ShopPrintSettingsRepository shopPrintSettingsRepository;
    private final PricingService pricingService;
    private final ObjectMapper objectMapper;

    public CustomerEstimateController(QrSessionRepository qrSessionRepository,
                                      PrintJobRepository printJobRepository,
                                      PrintJobSettingsRepository jobSettingsRepository,
                                      ShopPrintSettingsRepository shopPrintSettingsRepository,
                                      PricingService pricingService,
                                      ObjectMapper objectMapper) {
        this.qrSessionRepository = qrSessionRepository;
        this.printJobRepository = printJobRepository;
        this.jobSettingsRepository = jobSettingsRepository;
        this.shopPrintSettingsRepository = shopPrintSettingsRepository;
        this.pricingService = pricingService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/estimate")
    @Transactional
    public ApiResponse<PricingService.PriceBreakdown> estimateAndSaveOptions(
            @PathVariable String sessionToken,
            @RequestBody PricingService.PrintOptionSelection selection) {
        QrSession session = qrSessionRepository.findBySessionToken(sessionToken)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        if (!"ACTIVE".equals(session.getStatus()) || session.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalStateException("Customer session has expired");
        }
        PrintJob job = printJobRepository.findByQrSessionIdAndStatus(session.getId(), "UPLOADED")
                .orElseThrow(() -> new ResourceNotFoundException("No uploaded files found for this session"));
        ShopPrintSettings shopPrintSettings = shopPrintSettingsRepository.findByShopId(session.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Shop print settings not found"));

        pricingService.validateAgainstShopSettings(selection, shopPrintSettings);
        PricingService.PriceBreakdown breakdown = pricingService.calculate(
                session.getShopId(), job.getTotalPages(), selection);

        PrintJobSettings jSettings = jobSettingsRepository.findByJobIdAndShopId(job.getId(), session.getShopId())
                .orElseGet(() -> {
                    PrintJobSettings s = new PrintJobSettings();
                    s.setShopId(session.getShopId());
                    s.setJobId(job.getId());
                    return s;
                });
        jSettings.setColorMode(selection.colorMode().trim().toUpperCase());
        jSettings.setPaperSize(selection.paperSize().trim().toUpperCase());
        jSettings.setCopies(selection.copies());
        jSettings.setOrientation(selection.orientation().trim().toUpperCase());
        jSettings.setDuplexMode(selection.duplexMode().trim().toUpperCase());
        String rangeMode = (selection.pageRangeMode() == null || selection.pageRangeMode().isBlank())
                ? "ALL" : selection.pageRangeMode().trim().toUpperCase();
        jSettings.setPageRangeMode(rangeMode);
        jSettings.setCustomPageRange("CUSTOM".equals(rangeMode) ? selection.customPageRange() : null);
        jSettings.setPagesPerSheet(Math.max(1, selection.pagesPerSheet()));
        jSettings.setPrintQuality(selection.printQuality().trim().toUpperCase());
        jSettings.setCollation(selection.collation());
        jobSettingsRepository.save(jSettings);

        job.setEstimatedAmount(breakdown.totalAmount());
        job.setFinalAmount(breakdown.totalAmount());
        try {
            job.setPriceBreakdownJson(objectMapper.writeValueAsString(breakdown));
        } catch (JsonProcessingException ignored) {
        }
        printJobRepository.save(job);

        return ApiResponse.ok(breakdown);
    }
}
