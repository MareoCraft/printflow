package com.printflow.printer;

import com.printflow.queue.PrintJobSettings;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Evaluates whether a physical printer supports a requested print job configuration.
 */
@Component
public class PrinterCapabilityMatcher {

    public boolean supports(Printer printer, PrintJobSettings settings) {
        if (!printer.isEnabled()) {
            return false;
        }
        if ("COLOR".equalsIgnoreCase(settings.getColorMode()) && !printer.isSupportsColor()) {
            return false;
        }
        if ("DOUBLE_SIDED".equalsIgnoreCase(settings.getDuplexMode()) && !printer.isSupportsDuplex()) {
            return false;
        }
        if (!csvContains(printer.getSupportedPaperSizes(), settings.getPaperSize())) {
            return false;
        }
        return csvContains(printer.getSupportedQualities(), settings.getPrintQuality());
    }

    private boolean csvContains(String csv, String target) {
        if (csv == null || csv.isBlank() || target == null) {
            return false;
        }
        Set<String> values = Arrays.stream(csv.split(","))
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return values.contains(target.trim().toUpperCase(Locale.ROOT));
    }
}
