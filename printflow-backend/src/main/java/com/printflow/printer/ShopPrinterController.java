package com.printflow.printer;

import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.shop.ShopLocation;
import com.printflow.shop.ShopLocationRepository;
import com.printflow.tenant.TenantContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shops/me/printers")
public class ShopPrinterController {

    private final PrinterRepository printerRepository;
    private final ShopLocationRepository locationRepository;
    private final TenantContextResolver tenantResolver;
    private final AuditService auditService;

    public ShopPrinterController(PrinterRepository printerRepository,
                                 ShopLocationRepository locationRepository,
                                 TenantContextResolver tenantResolver,
                                 AuditService auditService) {
        this.printerRepository = printerRepository;
        this.locationRepository = locationRepository;
        this.tenantResolver = tenantResolver;
        this.auditService = auditService;
    }

    public record PrinterRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 255) String systemName,
            @NotBlank String connectionType,
            String networkAddress,
            String ippUri,
            String driverName,
            boolean supportsColor,
            boolean supportsDuplex,
            @NotBlank String supportedPaperSizes,
            @NotBlank String supportedQualities,
            Integer priority,
            Boolean preferred,
            Boolean enabled,
            Boolean mock
    ) {}

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<List<Printer>> list() {
        return ApiResponse.ok(printerRepository.findByShopIdOrderByPriorityAscIdAsc(
                tenantResolver.requireCurrentShopId()));
    }

    @GetMapping("/{printerId}")
    @Transactional(readOnly = true)
    public ApiResponse<Printer> get(@PathVariable Long printerId) {
        Long shopId = tenantResolver.requireCurrentShopId();
        return ApiResponse.ok(printerRepository.findByIdAndShopId(printerId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Printer not found")));
    }

    @PostMapping
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ResponseEntity<ApiResponse<Printer>> add(
            @Valid @RequestBody PrinterRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        ShopLocation location = locationRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop location not found"));
        Printer printer = new Printer();
        printer.setShopId(shopId);
        printer.setLocationId(location.getId());
        printer.setStatus("UNKNOWN"); // Never fake live status before an agent reports it
        apply(printer, req);
        printer = printerRepository.save(printer);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRINTER_ADDED",
                "PRINTER", String.valueOf(printer.getId()), null, http.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Printer added", printer));
    }

    @PutMapping("/{printerId}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<Printer> update(
            @PathVariable Long printerId,
            @Valid @RequestBody PrinterRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        Printer printer = printerRepository.findByIdAndShopId(printerId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Printer not found"));
        apply(printer, req);
        printer = printerRepository.save(printer);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRINTER_UPDATED",
                "PRINTER", String.valueOf(printer.getId()), null, http.getRemoteAddr());
        return ApiResponse.ok("Printer updated", printer);
    }

    @DeleteMapping("/{printerId}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<Void> delete(
            @PathVariable Long printerId,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        Printer printer = printerRepository.findByIdAndShopId(printerId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Printer not found"));
        printerRepository.delete(printer);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRINTER_REMOVED",
                "PRINTER", String.valueOf(printerId), null, http.getRemoteAddr());
        return ApiResponse.ok("Printer removed", null);
    }

    private void apply(Printer p, PrinterRequest req) {
        p.setName(req.name().trim());
        p.setSystemName(req.systemName().trim());
        p.setConnectionType(req.connectionType().trim().toUpperCase());
        p.setNetworkAddress(req.networkAddress());
        p.setIppUri(req.ippUri());
        p.setDriverName(req.driverName());
        p.setSupportsColor(req.supportsColor());
        p.setSupportsDuplex(req.supportsDuplex());
        p.setSupportedPaperSizes(req.supportedPaperSizes().trim().toUpperCase());
        p.setSupportedQualities(req.supportedQualities().trim().toUpperCase());
        p.setPriority(req.priority() != null ? req.priority() : 10);
        p.setPreferred(Boolean.TRUE.equals(req.preferred()));
        p.setEnabled(req.enabled() == null || req.enabled());
        p.setMock(Boolean.TRUE.equals(req.mock()));
    }
}
