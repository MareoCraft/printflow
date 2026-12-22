package com.printflow.agent.printer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.attribute.standard.*;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Discovers real OS/Windows-installed printers (USB, Wi-Fi, WSD, and network) and inspects actual
 * driver capabilities using javax.print, supplemented by Windows PowerShell Get-Printer so no
 * connected printer is missed. Never fabricates live printer statuses.
 */
public class LocalPrinterDiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(LocalPrinterDiscoveryService.class);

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
        Map<String, DiscoveredPrinter> byName = new LinkedHashMap<>();

        // 1. Primary: Java Print Service API (provides rich capability metadata)
        try {
            PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
            if (services != null) {
                for (PrintService service : services) {
                    DiscoveredPrinter p = inspect(service);
                    byName.put(p.systemName().toLowerCase(Locale.ROOT), p);
                }
            }
            log.info("javax.print discovered {} printer(s)", byName.size());
        } catch (Exception ex) {
            log.warn("javax.print lookup failed: {}", ex.getMessage());
        }

        // 2. Windows fallback / enrichment: PowerShell Get-Printer catches USB/WSD/network printers
        //    that javax.print occasionally misses or lacks port/driver details for.
        if (isWindows()) {
            List<DiscoveredPrinter> winPrinters = discoverViaWindowsGetPrinter();
            log.info("Windows Get-Printer discovered {} printer(s)", winPrinters.size());
            for (DiscoveredPrinter wp : winPrinters) {
                String key = wp.systemName().toLowerCase(Locale.ROOT);
                if (!byName.containsKey(key)) {
                    byName.put(key, wp);
                } else {
                    DiscoveredPrinter existing = byName.get(key);
                    byName.put(key, new DiscoveredPrinter(
                            existing.name(),
                            existing.systemName(),
                            wp.connectionType(),
                            wp.driverName() != null ? wp.driverName() : existing.driverName(),
                            existing.supportsColor(),
                            existing.supportsDuplex(),
                            existing.supportedPaperSizes(),
                            existing.supportedQualities(),
                            "UNKNOWN".equals(existing.status()) ? wp.status() : existing.status(),
                            existing.lastErrorMessage()
                    ));
                }
            }
        }

        List<DiscoveredPrinter> result = new ArrayList<>(byName.values());
        for (DiscoveredPrinter p : result) {
            log.info("  -> Printer: '{}' [type={}, color={}, duplex={}, sizes={}, status={}]",
                    p.name(), p.connectionType(), p.supportsColor(), p.supportsDuplex(),
                    p.supportedPaperSizes(), p.status());
        }
        return result;
    }

    private List<DiscoveredPrinter> discoverViaWindowsGetPrinter() {
        List<DiscoveredPrinter> list = new ArrayList<>();
        String psCmd = "Get-Printer | ForEach-Object { " +
                "\"$($_.Name)`t$($_.DriverName)`t$($_.PortName)`t$($_.PrinterStatus)\" }";
        try {
            Process proc = new ProcessBuilder("powershell.exe", "-NoProfile", "-Command", psCmd)
                    .redirectErrorStream(false)
                    .start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    String[] parts = line.split("\t", -1);
                    if (parts.length < 4) continue;
                    String name = parts[0].trim();
                    if (name.isEmpty()) continue;
                    String driver = parts[1].trim();
                    String port = parts[2].trim();
                    String rawStatus = parts[3].trim();

                    String connType = classifyConnectionType(name, port);
                    String status = mapWindowsStatus(rawStatus);
                    list.add(new DiscoveredPrinter(
                            name, name, connType,
                            driver.isEmpty() ? null : driver,
                            false, false, "A4", "NORMAL", status, null
                    ));
                }
            }
            proc.waitFor(10, TimeUnit.SECONDS);
        } catch (Exception ex) {
            log.warn("Windows Get-Printer fallback skipped: {}", ex.getMessage());
        }
        return list;
    }

    private String classifyConnectionType(String name, String port) {
        String p = port == null ? "" : port.toUpperCase(Locale.ROOT);
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (p.startsWith("USB") || p.startsWith("LPT") || p.startsWith("COM")) {
            return "USB";
        }
        if (p.startsWith("IP_") || p.startsWith("TCP") || p.startsWith("WSD") || p.contains(".")
                || n.startsWith("\\\\") || n.contains("network") || n.contains("wi-fi") || n.contains("wifi")) {
            return "NETWORK";
        }
        return "USB";
    }

    private String mapWindowsStatus(String rawStatus) {
        String s = rawStatus == null ? "" : rawStatus.toUpperCase(Locale.ROOT);
        if (s.contains("NORMAL") || s.contains("IDLE")) return "IDLE";
        if (s.contains("PRINTING") || s.contains("BUSY") || s.contains("PROCESSING")) return "BUSY";
        if (s.contains("OFFLINE") || s.contains("PAUSED")) return "OFFLINE";
        if (s.contains("ERROR") || s.contains("JAM") || s.contains("OUT")) return "ERROR";
        return "UNKNOWN";
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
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
                name, name, connectionType, null,
                supportsColor, supportsDuplex, paperSizes, qualities, status, null
        );
    }

    private boolean detectColorSupport(PrintService service) {
        Object values = service.getSupportedAttributeValues(Chromaticity.class, null, null);
        if (values instanceof Chromaticity[] chroms) {
            for (Chromaticity c : chroms) {
                if (Chromaticity.COLOR.equals(c)) return true;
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
        if (sizes.isEmpty()) sizes.add("A4");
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
        if (quals.isEmpty()) quals.add("NORMAL");
        return String.join(",", quals);
    }

    private String detectStatus(PrintService service) {
        PrinterIsAcceptingJobs accepting = service.getAttribute(PrinterIsAcceptingJobs.class);
        if (PrinterIsAcceptingJobs.NOT_ACCEPTING_JOBS.equals(accepting)) return "ERROR";
        PrinterState state = service.getAttribute(PrinterState.class);
        if (PrinterState.STOPPED.equals(state)) return "ERROR";
        if (PrinterState.PROCESSING.equals(state)) return "BUSY";
        QueuedJobCount queue = service.getAttribute(QueuedJobCount.class);
        if (queue != null && queue.getValue() > 0) return "BUSY";
        if (PrinterState.IDLE.equals(state) || PrinterIsAcceptingJobs.ACCEPTING_JOBS.equals(accepting)) return "IDLE";
        return "UNKNOWN";
    }
}
