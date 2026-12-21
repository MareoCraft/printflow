package com.printflow.agent;

import com.printflow.agent.client.AgentApiClient;
import com.printflow.agent.config.AgentConfig;
import com.printflow.agent.printer.LocalPrinterDiscoveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Entry point for the independently deployable PrintFlow Windows Java Print Agent.
 * Discovers real local USB/network printers, detects driver capabilities, sends heartbeats,
 * and syncs printer statuses with the PrintFlow backend.
 */
public class PrintAgentApplication {

    private static final Logger log = LoggerFactory.getLogger(PrintAgentApplication.class);

    public static void main(String[] args) {
        AgentConfig config = AgentConfig.fromEnvironment();
        log.info("Starting PrintFlow Print Agent v{} (server={}, heartbeat={}s)",
                AgentConfig.AGENT_VERSION, config.serverBaseUrl(), config.heartbeatIntervalSeconds());

        LocalPrinterDiscoveryService discovery = new LocalPrinterDiscoveryService();
        List<LocalPrinterDiscoveryService.DiscoveredPrinter> initialPrinters = discovery.discover();
        log.info("Discovered {} local printer(s) on this machine", initialPrinters.size());

        if (config.agentCode().isBlank() || config.apiKey().isBlank()) {
            log.warn("PRINTFLOW_AGENT_CODE / PRINTFLOW_AGENT_API_KEY not set — running in discovery-only mode.");
            return;
        }

        AgentApiClient apiClient = new AgentApiClient(config);
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        Runtime.getRuntime().addShutdownHook(new Thread(scheduler::shutdownNow));

        scheduler.scheduleAtFixedRate(() -> {
            apiClient.sendHeartbeat();
            apiClient.syncPrinters(discovery.discover());
        }, 0, config.heartbeatIntervalSeconds(), TimeUnit.SECONDS);

        log.info("Print Agent loop running for agent code {}", config.agentCode());
    }
}
