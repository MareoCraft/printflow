@echo off
title PrintFlow Print Agent (No Java Required)
echo ============================================
echo   PrintFlow Windows Print Agent (No Java!)
echo ============================================
echo.

set "AGENT_PS1=%~dp0printflow-agent-win.ps1"
if "%PRINTFLOW_SERVER_URL%"=="" set "PRINTFLOW_SERVER_URL=https://printflow-6rtb.onrender.com"

if not exist "%AGENT_PS1%" (
    echo Downloading PrintFlow Windows Agent from %PRINTFLOW_SERVER_URL% ...
    curl -L --fail -o "%AGENT_PS1%" "%PRINTFLOW_SERVER_URL%/api/v1/public/agent/download/printflow-agent-win.ps1"
    if errorlevel 1 (
        echo [ERROR] Download failed. Check your internet connection and re-run.
        pause
        exit /b 1
    )
)

powershell -NoProfile -ExecutionPolicy Bypass -File "%AGENT_PS1%" -ServerUrl "%PRINTFLOW_SERVER_URL%"
pause
