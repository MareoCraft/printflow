package com.printflow.pricing;

import com.printflow.shop.ShopPaymentConfig;
import com.printflow.shop.ShopPaymentConfigRepository;
import com.printflow.shop.ShopPrintSettings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PricingService {

    private final PriceRuleRepository priceRuleRepository;
    private final ShopPaymentConfigRepository paymentConfigRepository;

    public PricingService(PriceRuleRepository priceRuleRepository,
                          ShopPaymentConfigRepository paymentConfigRepository) {
        this.priceRuleRepository = priceRuleRepository;
        this.paymentConfigRepository = paymentConfigRepository;
    }

    public record PrintOptionSelection(
            String colorMode,
            String paperSize,
            int copies,
            String orientation,
            String duplexMode,
            String pageRangeMode,
            String customPageRange,
            int pagesPerSheet,
            String printQuality,
            boolean collation
    ) {}

    public record PriceBreakdown(
            int totalDocumentPages,
            int selectedPages,
            int pagesPerSheet,
            int sheetsPerCopy,
            int copies,
            int totalBillableSheets,
            Long appliedRuleId,
            String appliedRuleName,
            BigDecimal pricePerPage,
            BigDecimal additionalCharge,
            BigDecimal subtotal,
            BigDecimal totalAmount,
            String currency
    ) {}

    public void validateAgainstShopSettings(PrintOptionSelection req, ShopPrintSettings ps) {
        requireAllowed(req.colorMode(), ps.getAllowedColorModes(), "Color mode");
        requireAllowed(req.paperSize(), ps.getAllowedPaperSizes(), "Paper size");
        requireAllowed(req.orientation(), ps.getAllowedOrientations(), "Orientation");
        requireAllowed(req.duplexMode(), ps.getAllowedDuplexModes(), "Duplex mode");
        requireAllowed(req.printQuality(), ps.getAllowedQualities(), "Print quality");
        requireAllowed(String.valueOf(req.pagesPerSheet()), ps.getAllowedPagesPerSheet(), "Pages per sheet");

        if (req.copies() < ps.getMinCopies() || req.copies() > ps.getMaxCopies()) {
            throw new IllegalArgumentException(
                    "Copies must be between " + ps.getMinCopies() + " and " + ps.getMaxCopies());
        }
        if ("CUSTOM".equalsIgnoreCase(req.pageRangeMode()) && !ps.isAllowCustomPageRange()) {
            throw new IllegalArgumentException("Custom page range is not allowed by this shop");
        }
    }

    @Transactional(readOnly = true)
    public PriceBreakdown calculate(Long shopId, int totalDocumentPages, PrintOptionSelection req) {
        if (totalDocumentPages <= 0) {
            throw new IllegalArgumentException("Document must contain at least 1 page");
        }
        int selectedPages = resolveSelectedPages(totalDocumentPages, req.pageRangeMode(), req.customPageRange());
        int nUp = Math.max(1, req.pagesPerSheet());
        int sheetsPerCopy = (int) Math.ceil((double) selectedPages / nUp);
        int totalBillableSheets = sheetsPerCopy * req.copies();

        PriceRule rule = findBestMatchingRule(shopId, req.colorMode(), req.paperSize(),
                req.duplexMode(), req.printQuality());

        BigDecimal subtotal = rule.getPricePerPage()
                .multiply(BigDecimal.valueOf(totalBillableSheets))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal additional = rule.getAdditionalCharge() != null
                ? rule.getAdditionalCharge().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal total = subtotal.add(additional).setScale(2, RoundingMode.HALF_UP);

        String currency = paymentConfigRepository.findByShopId(shopId)
                .map(ShopPaymentConfig::getCurrency)
                .orElse("INR");

        return new PriceBreakdown(
                totalDocumentPages,
                selectedPages,
                nUp,
                sheetsPerCopy,
                req.copies(),
                totalBillableSheets,
                rule.getId(),
                rule.getRuleName(),
                rule.getPricePerPage(),
                additional,
                subtotal,
                total,
                currency
        );
    }

    public int resolveSelectedPages(int totalDocumentPages, String mode, String customRange) {
        if (mode == null || "ALL".equalsIgnoreCase(mode.trim())) {
            return totalDocumentPages;
        }
        if (!"CUSTOM".equalsIgnoreCase(mode.trim())) {
            throw new IllegalArgumentException("Invalid pageRangeMode: " + mode);
        }
        if (customRange == null || customRange.isBlank()) {
            throw new IllegalArgumentException("customPageRange is required when pageRangeMode is CUSTOM");
        }
        Set<Integer> pages = new HashSet<>();
        for (String part : customRange.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.contains("-")) {
                String[] bounds = trimmed.split("-");
                if (bounds.length != 2) {
                    throw new IllegalArgumentException("Invalid page range segment: " + trimmed);
                }
                int start = parsePage(bounds[0].trim(), totalDocumentPages);
                int end = parsePage(bounds[1].trim(), totalDocumentPages);
                if (start > end) {
                    throw new IllegalArgumentException("Invalid page range (start > end): " + trimmed);
                }
                for (int p = start; p <= end; p++) {
                    pages.add(p);
                }
            } else {
                pages.add(parsePage(trimmed, totalDocumentPages));
            }
        }
        if (pages.isEmpty()) {
            throw new IllegalArgumentException("No valid pages selected in custom range");
        }
        return pages.size();
    }

    private int parsePage(String token, int maxPage) {
        int page;
        try {
            page = Integer.parseInt(token);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid page number: " + token);
        }
        if (page < 1 || page > maxPage) {
            throw new IllegalArgumentException("Page " + page + " is out of range (1-" + maxPage + ")");
        }
        return page;
    }

    private PriceRule findBestMatchingRule(Long shopId, String color, String paper, String duplex, String quality) {
        List<PriceRule> rules = priceRuleRepository.findByShopIdAndActiveTrue(shopId);
        // 1. Exact match on all 4 attributes
        return rules.stream()
                .filter(r -> r.getColorMode().equalsIgnoreCase(color)
                        && r.getPaperSize().equalsIgnoreCase(paper)
                        && r.getDuplexMode().equalsIgnoreCase(duplex)
                        && r.getPrintQuality().equalsIgnoreCase(quality))
                .findFirst()
                // 2. Fallback match on color + paper + duplex (any quality)
                .or(() -> rules.stream()
                        .filter(r -> r.getColorMode().equalsIgnoreCase(color)
                                && r.getPaperSize().equalsIgnoreCase(paper)
                                && r.getDuplexMode().equalsIgnoreCase(duplex))
                        .findFirst())
                // 3. Fallback match on color + paper (any duplex/quality)
                .or(() -> rules.stream()
                        .filter(r -> r.getColorMode().equalsIgnoreCase(color)
                                && r.getPaperSize().equalsIgnoreCase(paper))
                        .findFirst())
                .orElseThrow(() -> new IllegalArgumentException(
                        String.format("No active pricing rule configured for %s / %s. Please ask the shop admin to add a pricing rule in Shop Admin → Pricing Rules.",
                                color, paper)));
    }

    private void requireAllowed(String value, String csv, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required");
        }
        Set<String> allowed = Arrays.stream(csv.split(","))
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        if (!allowed.contains(value.trim().toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException(label + " '" + value + "' is not allowed by this shop");
        }
    }
}
