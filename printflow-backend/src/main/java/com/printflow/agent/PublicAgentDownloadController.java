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
 * Serves a ZERO-JAVA native Windows Print Agent (run-agent.bat + printflow-agent-win.ps1)
 * as direct downloads, plus the optional standalone Java fat JAR.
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

    @GetMapping(value = "/download/printflow-agent-win.ps1", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> downloadWindowsAgentScript(HttpServletRequest request) {
        String serverUrl = resolveServerUrl(request);
        String ps1 = buildWindowsPowerShellAgent(serverUrl);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"printflow-agent-win.ps1\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(ps1.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping(value = "/download/run-agent.bat", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> downloadLauncher(HttpServletRequest request) {
        String serverUrl = resolveServerUrl(request);
        String ps1Url = serverUrl + "/api/v1/public/agent/download/printflow-agent-win.ps1";
        String script = "@echo off\r\n"
                + "title PrintFlow Print Agent (No Java Required)\r\n"
                + "echo ============================================\r\n"
                + "echo   PrintFlow Windows Print Agent (No Java!)\r\n"
                + "echo ============================================\r\n"
                + "echo.\r\n"
                + "set \"AGENT_PS1=%~dp0printflow-agent-win.ps1\"\r\n"
                + "if not exist \"%AGENT_PS1%\" (\r\n"
                + "    echo Downloading PrintFlow Windows Agent...\r\n"
                + "    curl -L --fail -o \"%AGENT_PS1%\" \"" + ps1Url + "\"\r\n"
                + "    if errorlevel 1 (\r\n"
                + "        echo [ERROR] Download failed. Check your internet connection and re-run.\r\n"
                + "        pause\r\n"
                + "        exit /b 1\r\n"
                + "    )\r\n"
                + ")\r\n"
                + "set \"PRINTFLOW_SERVER_URL=" + serverUrl + "\"\r\n"
                + "powershell -NoProfile -ExecutionPolicy Bypass -File \"%AGENT_PS1%\" -ServerUrl \"%PRINTFLOW_SERVER_URL%\"\r\n"
                + "pause\r\n";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"run-agent.bat\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(script.getBytes(StandardCharsets.UTF_8));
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

    private String buildWindowsPowerShellAgent(String defaultServerUrl) {
        return "param(\r\n"
                + "    [string]$ServerUrl = $env:PRINTFLOW_SERVER_URL,\r\n"
                + "    [string]$AgentCode = $env:PRINTFLOW_AGENT_CODE,\r\n"
                + "    [string]$ApiKey    = $env:PRINTFLOW_AGENT_API_KEY,\r\n"
                + "    [int]$IntervalSec  = 30\r\n"
                + ")\r\n"
                + "$AgentVersion = '1.0.0-win-ps'\r\n"
                + "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12\r\n"
                + "if ([string]::IsNullOrWhiteSpace($ServerUrl)) { $ServerUrl = '" + defaultServerUrl + "' }\r\n"
                + "$ServerUrl = $ServerUrl.TrimEnd('/')\r\n"
                + "if ([string]::IsNullOrWhiteSpace($AgentCode)) { $AgentCode = (Read-Host 'Agent Code (e.g. AG-XXXXXX)').Trim() }\r\n"
                + "if ([string]::IsNullOrWhiteSpace($ApiKey))    { $ApiKey    = (Read-Host 'Agent API Key (pfa_...)').Trim() }\r\n"
                + "if ([string]::IsNullOrWhiteSpace($AgentCode) -or [string]::IsNullOrWhiteSpace($ApiKey)) {\r\n"
                + "    Write-Host '[ERROR] Agent Code and API Key are required.' -ForegroundColor Red; exit 1\r\n"
                + "}\r\n"
                + "$Headers = @{ 'X-Agent-Code' = $AgentCode; 'X-Agent-Api-Key' = $ApiKey; 'Content-Type' = 'application/json' }\r\n"
                + "function Get-LocalPrinters {\r\n"
                + "    $result = @()\r\n"
                + "    try {\r\n"
                + "        foreach ($p in (Get-Printer -ErrorAction Stop)) {\r\n"
                + "            $port = [string]$p.PortName; $name = [string]$p.Name\r\n"
                + "            $connType = if ($port -match '^(IP_|TCP|WSD)' -or $port -match '\\d+\\.\\d+\\.\\d+\\.\\d+' -or $name -match '^\\\\\\\\' -or $name -match 'network|wi-fi|wifi') { 'NETWORK' } else { 'USB' }\r\n"
                + "            $rs = ([string]$p.PrinterStatus).ToUpper()\r\n"
                + "            $st = if ($rs -match 'NORMAL|IDLE') { 'IDLE' } elseif ($rs -match 'PRINTING|BUSY|PROCESSING') { 'BUSY' } elseif ($rs -match 'OFFLINE|PAUSED') { 'OFFLINE' } elseif ($rs -match 'ERROR|JAM|OUT') { 'ERROR' } else { 'UNKNOWN' }\r\n"
                + "            $result += @{ name=$name; systemName=$name; connectionType=$connType; driverName=[string]$p.DriverName; supportsColor=$false; supportsDuplex=$false; supportedPaperSizes='A4'; supportedQualities='NORMAL'; status=$st; lastErrorMessage=$null }\r\n"
                + "        }\r\n"
                + "    } catch { Write-Host ('[WARN] Get-Printer error: ' + $_.Exception.Message) -ForegroundColor Yellow }\r\n"
                + "    return $result\r\n"
                + "}\r\n"
                + "Write-Host ''\r\n"
                + "Write-Host \"Connecting to $ServerUrl as $AgentCode (every ${IntervalSec}s)...\" -ForegroundColor Cyan\r\n"
                + "Write-Host 'Keep this window open while your shop is active. Press Ctrl+C to stop.' -ForegroundColor Gray\r\n"
                + "while ($true) {\r\n"
                + "    try {\r\n"
                + "        $hb = @{ hostName=$env:COMPUTERNAME; osVersion=[System.Environment]::OSVersion.VersionString; agentVersion=$AgentVersion } | ConvertTo-Json -Compress\r\n"
                + "        Invoke-RestMethod -Uri \"$ServerUrl/api/v1/agent/heartbeat\" -Method Post -Headers $Headers -Body $hb -TimeoutSec 20 | Out-Null\r\n"
                + "    } catch { Write-Host ('[WARN] Heartbeat failed: ' + $_.Exception.Message) -ForegroundColor Yellow }\r\n"
                + "    $list = @(Get-LocalPrinters)\r\n"
                + "    Write-Host ('[' + (Get-Date -Format 'HH:mm:ss') + '] Discovered ' + $list.Count + ' printer(s)') -ForegroundColor Green\r\n"
                + "    foreach ($p in $list) { Write-Host ('   -> ' + $p.name + ' [' + $p.connectionType + ', ' + $p.status + ']') }\r\n"
                + "    $json = if ($list.Count -eq 0) { '[]' } elseif ($list.Count -eq 1) { '[' + ($list[0] | ConvertTo-Json -Compress) + ']' } else { $list | ConvertTo-Json -Compress }\r\n"
                + "    try {\r\n"
                + "        Invoke-RestMethod -Uri \"$ServerUrl/api/v1/agent/printers/sync\" -Method Post -Headers $Headers -Body $json -TimeoutSec 20 | Out-Null\r\n"
                + "        Write-Host ('[' + (Get-Date -Format 'HH:mm:ss') + '] Synced successfully!') -ForegroundColor Cyan\r\n"
                + "    } catch { Write-Host ('[WARN] Printer sync failed: ' + $_.Exception.Message) -ForegroundColor Yellow }\r\n"
                + "    Start-Sleep -Seconds $IntervalSec\r\n"
                + "}\r\n";
    }

    private Path locateAgentJar() {
        List<Path> candidates = List.of(
                configuredJarPath != null && !configuredJarPath.isBlank() ? Path.of(configuredJarPath) : Path.of("/app/printflow-agent.jar"),
                Path.of("/app/printflow-agent.jar"),
                Path.of("printflow-agent/target/printflow-agent-0.1.0-SNAPSHOT.jar"),
                Path.of("../printflow-agent/target/printflow-agent-0.1.0-SNAPSHOT.jar")
        );
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) return p;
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
