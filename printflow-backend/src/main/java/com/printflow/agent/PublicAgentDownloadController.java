package com.printflow.agent;

import com.printflow.common.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Serves both the standalone PrintFlow Print Agent fat JAR and a self-bootstrapping
 * Windows launcher (run-agent.bat) that auto-downloads the JAR on first run.
 */
@RestController
@RequestMapping("/api/v1/public/agent")
public class PublicAgentDownloadController {

    private final String frontendBaseUrl;
    private final String configuredJarPath;

    public PublicAgentDownloadController(
            @Value("${printflow.frontend.base-url:https://printflow-6rtb.onrender.com}") String frontendBaseUrl,
            @Value("${printflow.agent.jar-path:}") String configuredJarPath) {
        this.frontendBaseUrl = frontendBaseUrl;
        this.configuredJarPath = configuredJarPath;
    }

    @GetMapping(value = "/download/printflow-agent-0.1.0-SNAPSHOT.jar", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> downloadAgentJar() throws IOException {
        Path jar = locateAgentJar();
        if (jar == null) {
            throw new ResourceNotFoundException("Print Agent JAR is not available on this server.");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"printflow-agent-0.1.0-SNAPSHOT.jar\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(Files.readAllBytes(jar));
    }

    @GetMapping(value = "/download/run-agent.bat", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> downloadLauncher(HttpServletRequest request) {
        String serverUrl = resolveServerUrl(request);
        String jarUrl = serverUrl + "/api/v1/public/agent/download/printflow-agent-0.1.0-SNAPSHOT.jar";
        String script = "@echo off\r\n"
                + "title PrintFlow Print Agent\r\n"
                + "echo ============================================\r\n"
                + "echo   PrintFlow Windows Print Agent\r\n"
                + "echo ============================================\r\n"
                + "echo.\r\n"
                + "set \"JAR_FILE=%~dp0printflow-agent-0.1.0-SNAPSHOT.jar\"\r\n"
                + "if not exist \"%JAR_FILE%\" if exist \"%~dp0target\\printflow-agent-0.1.0-SNAPSHOT.jar\" set \"JAR_FILE=%~dp0target\\printflow-agent-0.1.0-SNAPSHOT.jar\"\r\n"
                + "if not exist \"%JAR_FILE%\" (\r\n"
                + "    echo Downloading PrintFlow Print Agent...\r\n"
                + "    curl -L --fail -o \"%JAR_FILE%\" \"" + jarUrl + "\"\r\n"
                + "    if errorlevel 1 (\r\n"
                + "        echo.\r\n"
                + "        echo [ERROR] Could not download printflow-agent-0.1.0-SNAPSHOT.jar.\r\n"
                + "        echo Check your internet connection or download it manually from:\r\n"
                + "        echo " + jarUrl + "\r\n"
                + "        pause\r\n"
                + "        exit /b 1\r\n"
                + "    )\r\n"
                + "    echo Download complete!\r\n"
                + "    echo.\r\n"
                + ")\r\n"
                + "java -version >nul 2>&1\r\n"
                + "if errorlevel 1 (\r\n"
                + "    echo [ERROR] Java 21+ is not installed on this PC.\r\n"
                + "    echo Download Java 21 from https://adoptium.net/ and re-run.\r\n"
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

    private Path locateAgentJar() {
        List<Path> candidates = List.of(
                configuredJarPath != null && !configuredJarPath.isBlank() ? Path.of(configuredJarPath) : Path.of("/app/printflow-agent.jar"),
                Path.of("/app/printflow-agent.jar"),
                Path.of("printflow-agent/target/printflow-agent-0.1.0-SNAPSHOT.jar"),
                Path.of("../printflow-agent/target/printflow-agent-0.1.0-SNAPSHOT.jar")
        );
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                return p;
            }
        }
        return null;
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
