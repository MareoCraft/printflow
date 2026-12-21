package com.printflow.pricing;

import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.tenant.TenantContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/shops/me/pricing")
public class PricingController {

    private final PriceRuleRepository priceRuleRepository;
    private final TenantContextResolver tenantResolver;
    private final AuditService auditService;

    public PricingController(PriceRuleRepository priceRuleRepository,
                             TenantContextResolver tenantResolver,
                             AuditService auditService) {
        this.priceRuleRepository = priceRuleRepository;
        this.tenantResolver = tenantResolver;
        this.auditService = auditService;
    }

    public record PriceRuleRequest(
            @NotBlank String ruleName,
            @NotBlank String colorMode,
            @NotBlank String paperSize,
            @NotBlank String duplexMode,
            @NotBlank String printQuality,
            @NotNull @DecimalMin("0.00") BigDecimal pricePerPage,
            @DecimalMin("0.00") BigDecimal additionalCharge,
            Boolean active
    ) {}

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<List<PriceRule>> list() {
        return ApiResponse.ok(priceRuleRepository.findByShopId(tenantResolver.requireCurrentShopId()));
    }

    @PostMapping
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ResponseEntity<ApiResponse<PriceRule>> create(
            @Valid @RequestBody PriceRuleRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        PriceRule rule = new PriceRule();
        rule.setShopId(shopId);
        apply(rule, req);
        rule = priceRuleRepository.save(rule);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRICE_RULE_CREATED",
                "PRICE_RULE", String.valueOf(rule.getId()), null, http.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Price rule created", rule));
    }

    @PutMapping("/{ruleId}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<PriceRule> update(
            @PathVariable Long ruleId,
            @Valid @RequestBody PriceRuleRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        PriceRule rule = priceRuleRepository.findByIdAndShopId(ruleId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Price rule not found"));
        apply(rule, req);
        rule = priceRuleRepository.save(rule);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRICE_RULE_UPDATED",
                "PRICE_RULE", String.valueOf(rule.getId()), null, http.getRemoteAddr());
        return ApiResponse.ok("Price rule updated", rule);
    }

    @DeleteMapping("/{ruleId}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<Void> delete(
            @PathVariable Long ruleId,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        PriceRule rule = priceRuleRepository.findByIdAndShopId(ruleId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Price rule not found"));
        priceRuleRepository.delete(rule);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRICE_RULE_DELETED",
                "PRICE_RULE", String.valueOf(ruleId), null, http.getRemoteAddr());
        return ApiResponse.ok("Price rule deleted", null);
    }

    private void apply(PriceRule rule, PriceRuleRequest req) {
        rule.setRuleName(req.ruleName().trim());
        rule.setColorMode(req.colorMode().trim().toUpperCase());
        rule.setPaperSize(req.paperSize().trim().toUpperCase());
        rule.setDuplexMode(req.duplexMode().trim().toUpperCase());
        rule.setPrintQuality(req.printQuality().trim().toUpperCase());
        rule.setPricePerPage(req.pricePerPage());
        rule.setAdditionalCharge(req.additionalCharge() != null ? req.additionalCharge() : BigDecimal.ZERO);
        rule.setActive(req.active() == null || req.active());
    }
}
