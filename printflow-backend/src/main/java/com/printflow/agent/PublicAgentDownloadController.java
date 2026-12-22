package com.printflow.agent;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Serves a ready-to-run Windows batch launcher as a direct file download (attachment)
 * pre-configured with the active PrintFlow server URL.
 */
@RestController
@RequestMapping("/api/v1/public/agent")
public class PublicAgentDownloadController {

    private final String frontendBaseUrl;

    public PublicAgentDownloadController(
            @Value("${printflow.frontend.base-url:https://printflow-6rtb.onrender.com}") String frontendBaseUrl) {
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @GetMapping(value = "/download/run-agent.bat", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> downloadLauncher(HttpServletRequest request) {
        String serverUrl = resolveServerUrl(request);
        String script = "@echo off\r\n"
                + "title PrintFlow Print Agent\r\n"
                + "echo ============================================\r\n"
                + "echo   PrintFlow Windows Print Agent\r\n"
                + "echo ============================================\r\n"
                + "echo.\r\n"
                + "set \"JAR_FILE=%~dp0printflow-agent-0.1.0-SNAPSHOT.jar\"\r\n"
                + "if not exist \"%JAR_FILE%\" set \"JAR_FILE=%~dp0target\\printflow-agent-0.1.0-SNAPSHOT.jar\"\r\n"
                + "if not exist \"%JAR_FILE%\" (\r\n"
                + "    echo [ERROR] Could not find printflow-agent-0.1.0-SNAPSHOT.jar\r\n"
                + "    echo Place printflow-agent-0.1.0-SNAPSHOT.jar in the same folder as run-agent.bat and re-run.\r\n"
                + "    pause\r\n"
                + "    exit /b 1\r\n"
                + ")\r\n"
                + "if \"%PRINTFLOW_SERVER_URL%\"==\"\" set \"PRINTFLOW_SERVER_URL=" + serverUrl + "\"\r\n"
                + "if \"%PRINTFLOW_AGENT_CODE%\"==\"\" set /p PRINTFLOW_AGENT_CODE=\"Agent Code (e.g. AG-XXXXXX): \"\r\n"
                + "if \"%PRINTFLOW_AGENT_API_KEY%\"==\"\" set /p PRINTFLOW_AGENT_API_KEY=\"Agent API Key (pfa_...): \"\r\n"
                + "echo.\r\n"
                + "echo Connecting to %PRINTFLOW_SERVER_URL% ...\r\n"
                + "java -jar \"%JAR_FILE%\"\r\n"
                + "pause\r\n";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"run-agent.bat\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(script.getBytes(StandardCharsets.UTF_8));
    }

    private String resolveServerUrl(HttpServletRequest req) {
        if (frontendBaseUrl != null && !frontendBaseUrl.isBlank()
                && !frontendBaseUrl.contains("localhost")) {
            return frontendBaseUrl.replaceAll("/+$", "");
        }
        String proto = req.getHeader("X-Forwarded-Proto");
        if (proto == null || proto.isBlank()) proto = req.getScheme();
        String host = req.getHeader("X-Forwarded-Host");
        if (host == null || host.isBlank()) host = req.getServerName();
        int port = req.getServerPort();
        boolean standardPort = ("http".equalsIgnoreCase(proto) && port == 80)
                || ("https".equalsIgnoreCase(proto) && port == 443);
        return proto + "://" + host + (standardPort || host.contains(":") ? "" : ":" + port);
    }
}
