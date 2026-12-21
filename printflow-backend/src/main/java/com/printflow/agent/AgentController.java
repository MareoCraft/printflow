package com.printflow.agent;

import com.printflow.common.ApiResponse;
import com.printflow.printer.Printer;
import com.printflow.printer.PrinterRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Endpoints called exclusively by the Windows Java Print Agent using X-Agent-Code / X-Agent-Api-Key.
 * Every operation is strictly confined to the authenticated agent's shopId.
 */
@RestController
@RequestMapping("/api/v1/agent")
public class AgentController {

    private final AgentAuthService agentAuthService;
    private final PrintAgentRepository agentRepository;
    private final PrinterRepository printerRepository;

    public AgentController(AgentAuthService agentAuthService,
                           PrintAgentRepository agentRepository,
                           PrinterRepository printerRepository) {
        this.agentAuthService = agentAuthService;
        this.agentRepository = agentRepository;
        this.printerRepository = printerRepository;
    }

    public record HeartbeatRequest(String hostName, String osVersion, String agentVersion) {}

    public record DiscoveredPrinterPayload(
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

    @PostMapping("/heartbeat")
    @Transactional
    public ApiResponse<Map<String, Object>> heartbeat(
            @RequestHeader(value = "X-Agent-Code", required = false) String agentCode,
            @RequestHeader(value = "X-Agent-Api-Key", required = false) String apiKey,
            @RequestBody(required = false) HeartbeatRequest req) {
        PrintAgent agent = agentAuthService.authenticate(agentCode, apiKey);
        agent.setStatus("ONLINE");
        agent.setLastHeartbeatAt(Instant.now());
        if (req != null) {
            if (req.hostName() != null) agent.setHostName(req.hostName());
            if (req.osVersion() != null) agent.setOsVersion(req.osVersion());
            if (req.agentVersion() != null) agent.setAgentVersion(req.agentVersion());
        }
        agentRepository.save(agent);
        return ApiResponse.ok(Map.of("agentCode", agent.getAgentCode(), "status", "ONLINE"));
    }

    @PostMapping("/printers/sync")
    @Transactional
    public ApiResponse<List<Printer>> syncPrinters(
            @RequestHeader(value = "X-Agent-Code", required = false) String agentCode,
            @RequestHeader(value = "X-Agent-Api-Key", required = false) String apiKey,
            @RequestBody List<DiscoveredPrinterPayload> printers) {
        PrintAgent agent = agentAuthService.authenticate(agentCode, apiKey);
        Instant now = Instant.now();
        List<Printer> synced = new ArrayList<>();

        for (DiscoveredPrinterPayload payload : printers) {
            if (payload.systemName() == null || payload.systemName().isBlank()) continue;
            Printer printer = printerRepository
                    .findByShopIdAndAgentIdAndSystemName(agent.getShopId(), agent.getId(), payload.systemName().trim())
                    .orElseGet(() -> {
                        Printer p = new Printer();
                        p.setShopId(agent.getShopId());
                        p.setLocationId(agent.getLocationId());
                        p.setAgentId(agent.getId());
                        p.setSystemName(payload.systemName().trim());
                        p.setName(payload.name() != null && !payload.name().isBlank()
                                ? payload.name().trim() : payload.systemName().trim());
                        p.setEnabled(true);
                        p.setPriority(10);
                        p.setMock(false);
                        return p;
                    });
            printer.setConnectionType(payload.connectionType() != null
                    ? payload.connectionType().trim().toUpperCase() : "USB");
            printer.setDriverName(payload.driverName());
            printer.setSupportsColor(payload.supportsColor());
            printer.setSupportsDuplex(payload.supportsDuplex());
            printer.setSupportedPaperSizes(payload.supportedPaperSizes() != null
                    ? payload.supportedPaperSizes().toUpperCase() : "A4");
            printer.setSupportedQualities(payload.supportedQualities() != null
                    ? payload.supportedQualities().toUpperCase() : "NORMAL");
            printer.setStatus(payload.status() != null ? payload.status().toUpperCase() : "UNKNOWN");
            printer.setLastErrorMessage(payload.lastErrorMessage());
            printer.setLastStatusAt(now);
            synced.add(printerRepository.save(printer));
        }

        agent.setStatus("ONLINE");
        agent.setLastHeartbeatAt(now);
        agentRepository.save(agent);
        return ApiResponse.ok("Synced " + synced.size() + " printer(s)", synced);
    }
}
