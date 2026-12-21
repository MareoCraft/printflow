package com.printflow.agent;

import com.printflow.agent.printer.LocalPrinterDiscoveryService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class LocalPrinterDiscoveryServiceTest {

    @Test
    void discoversSystemPrintersSafely() {
        LocalPrinterDiscoveryService service = new LocalPrinterDiscoveryService();
        List<LocalPrinterDiscoveryService.DiscoveredPrinter> printers = service.discover();
        assertNotNull(printers);
    }
}
