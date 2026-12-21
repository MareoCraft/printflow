package com.printflow.agent.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.printflow.agent.config.AgentConfig;
import com.printflow.agent.printer.LocalPrinterDiscoveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

public class AgentApiClient {

    private static final Logger log = LoggerFactory.getLogger(AgentApiClient.class);

    private final AgentConfig config;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public AgentApiClient(AgentConfig config) {
        this.config = config;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    public boolean sendHeartbeat() {
        try {
            String host = InetAddress.getLocalHost().getHostName();
            String payload = objectMapper.writeValueAsString(Map.of(
                    "hostName", host,
                    "osVersion", System.getProperty("os.name") + " " + System.getProperty("os.version"),
                    "agentVersion", AgentConfig.AGENT_VERSION
            ));
            HttpResponse<String> response = postJson("/api/v1/agent/heartbeat", payload);
            boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
            if (!ok) {
                log.warn("Heartbeat failed: HTTP {} {}", response.statusCode(), response.body());
            }
            return ok;
        } catch (Exception ex) {
            log.warn("Heartbeat error: {}", ex.getMessage());
            return false;
        }
    }

    public boolean syncPrinters(List<LocalPrinterDiscoveryService.DiscoveredPrinter> printers) {
        try {
            String payload = objectMapper.writeValueAsString(printers);
            HttpResponse<String> response = postJson("/api/v1/agent/printers/sync", payload);
            boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
            if (ok) {
                log.info("Synced {} local printer(s) with PrintFlow backend", printers.size());
            } else {
                log.warn("Printer sync failed: HTTP {} {}", response.statusCode(), response.body());
            }
            return ok;
        } catch (Exception ex) {
            log.warn("Printer sync error: {}", ex.getMessage());
            return false;
        }
    }

    private HttpResponse<String> postJson(String path, String jsonBody) throws Exception {
        String base = config.serverBaseUrl().replaceAll("/+$", "");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("X-Agent-Code", config.agentCode())
                .header("X-Agent-Api-Key", config.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
