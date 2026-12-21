package com.printflow.agent.printer;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.attribute.standard.*;
import java.util.*;

/**
 * Discovers real OS/Windows-installed printers (USB and network) and inspects actual driver capabilities
 * using javax.print. Never fabricates live printer statuses.
 */
public class LocalPrinterDiscoveryService {

    public record DiscoveredPrinter(
            String name,
            String systemName,
            String connectionType,
            String driverName,
            boolean supportsColor,
            boolean supportsDuplex,
            String supportedPaperSizes,
            String supportedQualities,
            String status,
            String lastErrorMessage
    ) {}

    public List<DiscoveredPrinter> discover() {
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        List<DiscoveredPrinter> result = new ArrayList<>();
        if (services == null) {
            return result;
        }
        for (PrintService service : services) {
            result.add(inspect(service));
        }
        return result;
    }

    private DiscoveredPrinter inspect(PrintService service) {
        String name = service.getName();
        boolean supportsColor = detectColorSupport(service);
        boolean supportsDuplex = detectDuplexSupport(service);
        String paperSizes = detectPaperSizes(service);
        String qualities = detectQualities(service);
        String status = detectStatus(service);
        String connectionType = name.startsWith("\\\\") || name.toLowerCase(Locale.ROOT).contains("network")
                ? "NETWORK" : "USB";

        return new DiscoveredPrinter(
                name,
                name,
                connectionType,
                null,
                supportsColor,
                supportsDuplex,
                paperSizes,
                qualities,
                status,
                null
        );
    }

    private boolean detectColorSupport(PrintService service) {
        Object values = service.getSupportedAttributeValues(Chromaticity.class, null, null);
        if (values instanceof Chromaticity[] chroms) {
            for (Chromaticity c : chroms) {
                if (Chromaticity.COLOR.equals(c)) {
                    return true;
                }
            }
        }
        ColorSupported cs = service.getAttribute(ColorSupported.class);
        return ColorSupported.SUPPORTED.equals(cs);
    }

    private boolean detectDuplexSupport(PrintService service) {
        Object values = service.getSupportedAttributeValues(Sides.class, null, null);
        if (values instanceof Sides[] sides) {
            for (Sides s : sides) {
                if (Sides.DUPLEX.equals(s) || Sides.TUMBLE.equals(s) || Sides.TWO_SIDED_LONG_EDGE.equals(s)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String detectPaperSizes(PrintService service) {
        Set<String> sizes = new LinkedHashSet<>();
        Object values = service.getSupportedAttributeValues(Media.class, null, null);
        if (values instanceof Media[] medias) {
            for (Media m : medias) {
                if (MediaSizeName.ISO_A4.equals(m)) sizes.add("A4");
                else if (MediaSizeName.ISO_A3.equals(m)) sizes.add("A3");
                else if (MediaSizeName.ISO_A5.equals(m)) sizes.add("A5");
                else if (MediaSizeName.NA_LETTER.equals(m)) sizes.add("LETTER");
                else if (MediaSizeName.NA_LEGAL.equals(m)) sizes.add("LEGAL");
            }
        }
        if (sizes.isEmpty()) {
            sizes.add("A4");
        }
        return String.join(",", sizes);
    }

    private String detectQualities(PrintService service) {
        Set<String> quals = new LinkedHashSet<>();
        Object values = service.getSupportedAttributeValues(PrintQuality.class, null, null);
        if (values instanceof PrintQuality[] list) {
            for (PrintQuality q : list) {
                if (PrintQuality.DRAFT.equals(q)) quals.add("DRAFT");
                else if (PrintQuality.NORMAL.equals(q)) quals.add("NORMAL");
                else if (PrintQuality.HIGH.equals(q)) quals.add("HIGH");
            }
        }
        if (quals.isEmpty()) {
            quals.add("NORMAL");
        }
        return String.join(",", quals);
    }

    private String detectStatus(PrintService service) {
        PrinterIsAcceptingJobs accepting = service.getAttribute(PrinterIsAcceptingJobs.class);
        if (PrinterIsAcceptingJobs.NOT_ACCEPTING_JOBS.equals(accepting)) {
            return "ERROR";
        }
        PrinterState state = service.getAttribute(PrinterState.class);
        if (PrinterState.STOPPED.equals(state)) {
            return "ERROR";
        }
        if (PrinterState.PROCESSING.equals(state)) {
            return "BUSY";
        }
        QueuedJobCount queue = service.getAttribute(QueuedJobCount.class);
        if (queue != null && queue.getValue() > 0) {
            return "BUSY";
        }
        if (PrinterState.IDLE.equals(state) || PrinterIsAcceptingJobs.ACCEPTING_JOBS.equals(accepting)) {
            return "IDLE";
        }
        return "UNKNOWN";
    }
}
