# PrintFlow Native Windows Print Agent (Zero Java Required!)
# Uses built-in Windows PowerShell + Get-Printer to discover real USB/Wi-Fi/network printers
# and sync them with PrintFlow every 30 seconds.

param(
    [string]$ServerUrl = $env:PRINTFLOW_SERVER_URL,
    [string]$AgentCode = $env:PRINTFLOW_AGENT_CODE,
    [string]$ApiKey    = $env:PRINTFLOW_AGENT_API_KEY,
    [int]$IntervalSec  = 30
)

$AgentVersion = "1.0.0-win-ps"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

Write-Host "============================================" -ForegroundColor Cyan
Write-Host "  PrintFlow Windows Print Agent (No Java!)" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host ""

if ([string]::IsNullOrWhiteSpace($ServerUrl)) {
    $ServerUrl = "https://printflow-6rtb.onrender.com"
}
$ServerUrl = $ServerUrl.TrimEnd("/")

if ([string]::IsNullOrWhiteSpace($AgentCode)) {
    $AgentCode = (Read-Host "Agent Code (e.g. AG-XXXXXX)").Trim()
}
if ([string]::IsNullOrWhiteSpace($ApiKey)) {
    $ApiKey = (Read-Host "Agent API Key (pfa_...)").Trim()
}

if ([string]::IsNullOrWhiteSpace($AgentCode) -or [string]::IsNullOrWhiteSpace($ApiKey)) {
    Write-Host "[ERROR] Agent Code and API Key are required." -ForegroundColor Red
    exit 1
}

$Headers = @{
    "X-Agent-Code"    = $AgentCode
    "X-Agent-Api-Key" = $ApiKey
    "Content-Type"    = "application/json"
}

function Get-LocalPrinters {
    $result = @()
    try {
        $printers = Get-Printer -ErrorAction Stop
        foreach ($p in $printers) {
            $port = [string]$p.PortName
            $name = [string]$p.Name
            $connType = "USB"
            if ($port -match "^(IP_|TCP|WSD)" -or $port -match "\d+\.\d+\.\d+\.\d+" -or $name -match "^\\\\" -or $name -match "network|wi-fi|wifi") {
                $connType = "NETWORK"
            }

            $rawStatus = ([string]$p.PrinterStatus).ToUpper()
            $status = "UNKNOWN"
            if ($rawStatus -match "NORMAL|IDLE") { $status = "IDLE" }
            elseif ($rawStatus -match "PRINTING|BUSY|PROCESSING") { $status = "BUSY" }
            elseif ($rawStatus -match "OFFLINE|PAUSED") { $status = "OFFLINE" }
            elseif ($rawStatus -match "ERROR|JAM|OUT") { $status = "ERROR" }

            $result += @{
                name                = $name
                systemName          = $name
                connectionType      = $connType
                driverName          = [string]$p.DriverName
                supportsColor       = $false
                supportsDuplex      = $false
                supportedPaperSizes = "A4"
                supportedQualities  = "NORMAL"
                status              = $status
                lastErrorMessage    = $null
            }
        }
    } catch {
        Write-Host "[WARN] Get-Printer error: $($_.Exception.Message)" -ForegroundColor Yellow
    }
    return $result
}

function Send-Heartbeat {
    $body = @{
        hostName     = $env:COMPUTERNAME
        osVersion    = [System.Environment]::OSVersion.VersionString
        agentVersion = $AgentVersion
    } | ConvertTo-Json -Compress
    try {
        Invoke-RestMethod -Uri "$ServerUrl/api/v1/agent/heartbeat" -Method Post -Headers $Headers -Body $body -TimeoutSec 20 | Out-Null
        return $true
    } catch {
        Write-Host "[WARN] Heartbeat failed: $($_.Exception.Message)" -ForegroundColor Yellow
        return $false
    }
}

function Sync-Printers {
    $list = @(Get-LocalPrinters)
    Write-Host "[$(Get-Date -Format 'HH:mm:ss')] Discovered $($list.Count) printer(s):" -ForegroundColor Green
    foreach ($p in $list) {
        Write-Host "   -> $($p.name) [$($p.connectionType), $($p.status)]"
    }
    if ($list.Count -eq 0) {
        $json = "[]"
    } elseif ($list.Count -eq 1) {
        $json = "[" + ($list[0] | ConvertTo-Json -Compress) + "]"
    } else {
        $json = $list | ConvertTo-Json -Compress
    }
    try {
        Invoke-RestMethod -Uri "$ServerUrl/api/v1/agent/printers/sync" -Method Post -Headers $Headers -Body $json -TimeoutSec 20 | Out-Null
        Write-Host "[$(Get-Date -Format 'HH:mm:ss')] Synced successfully with $ServerUrl" -ForegroundColor Cyan
    } catch {
        Write-Host "[WARN] Printer sync failed: $($_.Exception.Message)" -ForegroundColor Yellow
    }
}

Write-Host ""
Write-Host "Connecting to $ServerUrl as $AgentCode (every ${IntervalSec}s)..." -ForegroundColor White
Write-Host "Keep this window open while your print shop is active. Press Ctrl+C to stop." -ForegroundColor Gray
Write-Host ""

while ($true) {
    Send-Heartbeat | Out-Null
    Sync-Printers
    Start-Sleep -Seconds $IntervalSec
}
