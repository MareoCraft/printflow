package com.printflow.shop;

import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.tenant.TenantContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shops/me")
public class ShopSettingsController {

    private final ShopSettingsRepository settingsRepository;
    private final ShopPrintSettingsRepository printSettingsRepository;
    private final TenantContextResolver tenantResolver;
    private final AuditService auditService;

    public ShopSettingsController(ShopSettingsRepository settingsRepository,
                                  ShopPrintSettingsRepository printSettingsRepository,
                                  TenantContextResolver tenantResolver,
                                  AuditService auditService) {
        this.settingsRepository = settingsRepository;
        this.printSettingsRepository = printSettingsRepository;
        this.tenantResolver = tenantResolver;
        this.auditService = auditService;
    }

    public record UpdateShopSettingsRequest(
            String primaryColor,
            String brandTagline,
            boolean autoPrintEnabled,
            boolean manualApprovalRequired,
            boolean queuePaused,
            @Min(0) @Max(10) int maxRetryAttempts,
            @Min(5) @Max(10080) int jobExpirationMinutes,
            @NotBlank String failedJobPolicy,
            @Min(1) @Max(720) int fileRetentionHours,
            @Min(5) @Max(240) int customerSessionTtlMinutes,
            @Min(1) @Max(200) int maxUploadMb,
            @NotBlank String allowedFormats
    ) {}

    public record UpdatePrintSettingsRequest(
            @NotBlank String defaultColorMode,
            @NotBlank String defaultPaperSize,
            @Min(1) int defaultCopies,
            @Min(1) int minCopies,
            @Min(1) @Max(500) int maxCopies,
            @NotBlank String defaultOrientation,
            @NotBlank String defaultDuplexMode,
            @NotBlank String defaultPrintQuality,
            int defaultPagesPerSheet,
            boolean defaultCollation,
            @NotBlank String allowedColorModes,
            @NotBlank String allowedPaperSizes,
            @NotBlank String allowedOrientations,
            @NotBlank String allowedDuplexModes,
            @NotBlank String allowedQualities,
            @NotBlank String allowedPagesPerSheet,
            boolean allowCustomPageRange
    ) {}

    @GetMapping("/settings")
    @Transactional(readOnly = true)
    public ApiResponse<ShopSettings> getSettings() {
        Long shopId = tenantResolver.requireCurrentShopId();
        return ApiResponse.ok(settingsRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found")));
    }

    @PutMapping("/settings")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<ShopSettings> updateSettings(
            @Valid @RequestBody UpdateShopSettingsRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        ShopSettings s = settingsRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found"));
        s.setPrimaryColor(req.primaryColor());
        s.setBrandTagline(req.brandTagline());
        s.setAutoPrintEnabled(req.autoPrintEnabled());
        s.setManualApprovalRequired(req.manualApprovalRequired());
        s.setQueuePaused(req.queuePaused());
        s.setMaxRetryAttempts(req.maxRetryAttempts());
        s.setJobExpirationMinutes(req.jobExpirationMinutes());
        s.setFailedJobPolicy(req.failedJobPolicy().trim().toUpperCase());
        s.setFileRetentionHours(req.fileRetentionHours());
        s.setCustomerSessionTtlMinutes(req.customerSessionTtlMinutes());
        s.setMaxUploadMb(req.maxUploadMb());
        s.setAllowedFormats(req.allowedFormats().trim().toUpperCase());
        s = settingsRepository.save(s);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "SHOP_SETTINGS_UPDATED",
                "SHOP_SETTINGS", String.valueOf(s.getId()), null, http.getRemoteAddr());
        return ApiResponse.ok("Shop settings updated", s);
    }

    @GetMapping("/print-settings")
    @Transactional(readOnly = true)
    public ApiResponse<ShopPrintSettings> getPrintSettings() {
        Long shopId = tenantResolver.requireCurrentShopId();
        return ApiResponse.ok(printSettingsRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Print settings not found")));
    }

    @PutMapping("/print-settings")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<ShopPrintSettings> updatePrintSettings(
            @Valid @RequestBody UpdatePrintSettingsRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        if (req.minCopies() > req.maxCopies()) {
            throw new IllegalArgumentException("minCopies cannot exceed maxCopies");
        }
        if (req.defaultCopies() < req.minCopies() || req.defaultCopies() > req.maxCopies()) {
            throw new IllegalArgumentException("defaultCopies must be between minCopies and maxCopies");
        }
        Long shopId = tenantResolver.requireCurrentShopId();
        ShopPrintSettings ps = printSettingsRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Print settings not found"));
        ps.setDefaultColorMode(req.defaultColorMode().trim().toUpperCase());
        ps.setDefaultPaperSize(req.defaultPaperSize().trim().toUpperCase());
        ps.setDefaultCopies(req.defaultCopies());
        ps.setMinCopies(req.minCopies());
        ps.setMaxCopies(req.maxCopies());
        ps.setDefaultOrientation(req.defaultOrientation().trim().toUpperCase());
        ps.setDefaultDuplexMode(req.defaultDuplexMode().trim().toUpperCase());
        ps.setDefaultPrintQuality(req.defaultPrintQuality().trim().toUpperCase());
        ps.setDefaultPagesPerSheet(req.defaultPagesPerSheet());
        ps.setDefaultCollation(req.defaultCollation());
        ps.setAllowedColorModes(req.allowedColorModes().trim().toUpperCase());
        ps.setAllowedPaperSizes(req.allowedPaperSizes().trim().toUpperCase());
        ps.setAllowedOrientations(req.allowedOrientations().trim().toUpperCase());
        ps.setAllowedDuplexModes(req.allowedDuplexModes().trim().toUpperCase());
        ps.setAllowedQualities(req.allowedQualities().trim().toUpperCase());
        ps.setAllowedPagesPerSheet(req.allowedPagesPerSheet().trim());
        ps.setAllowCustomPageRange(req.allowCustomPageRange());
        ps = printSettingsRepository.save(ps);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRINT_SETTINGS_UPDATED",
                "SHOP_PRINT_SETTINGS", String.valueOf(ps.getId()), null, http.getRemoteAddr());
        return ApiResponse.ok("Print settings updated", ps);
    }
}
