package com.printflow.printer;

import com.printflow.queue.PrintJobSettings;
import com.printflow.queue.PrintQueueRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Selects the best available, capability-compatible printer for a shop's print job.
 * Enforces sequential printing per printer while allowing parallel printing across distinct printers.
 */
@Service
public class PrinterSelectionService {

    private final PrinterRepository printerRepository;
    private final PrinterCapabilityMatcher capabilityMatcher;
    private final PrintQueueRepository queueRepository;

    public PrinterSelectionService(PrinterRepository printerRepository,
                                   PrinterCapabilityMatcher capabilityMatcher,
                                   PrintQueueRepository queueRepository) {
        this.printerRepository = printerRepository;
        this.capabilityMatcher = capabilityMatcher;
        this.queueRepository = queueRepository;
    }

    public Optional<Printer> selectBestAvailablePrinter(Long shopId, PrintJobSettings settings) {
        List<Printer> candidates = printerRepository
                .findByShopIdAndEnabledTrueOrderByPreferredDescPriorityAscIdAsc(shopId);

        for (Printer printer : candidates) {
            if (!"IDLE".equalsIgnoreCase(printer.getStatus())) {
                continue;
            }
            if (!capabilityMatcher.supports(printer, settings)) {
                continue;
            }
            if (queueRepository.existsByPrinterIdAndQueueStatus(printer.getId(), "DISPATCHED")) {
                continue;
            }
            return Optional.of(printer);
        }
        return Optional.empty();
    }
}
