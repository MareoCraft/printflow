@echo off
title PrintFlow Print Agent
echo ============================================
echo   PrintFlow Windows Print Agent
echo ============================================
echo.

if "%PRINTFLOW_SERVER_URL%"=="" (
    set /p PRINTFLOW_SERVER_URL="PrintFlow Server URL (e.g. https://printflow-wdjy.onrender.com): "
)
if "%PRINTFLOW_AGENT_CODE%"=="" (
    set /p PRINTFLOW_AGENT_CODE="Agent Code (e.g. AG-XXXXXX): "
)
if "%PRINTFLOW_AGENT_API_KEY%"=="" (
    set /p PRINTFLOW_AGENT_API_KEY="Agent API Key (pfa_...): "
)

echo.
echo Starting PrintFlow Print Agent...
java -jar "%~dp0target\printflow-agent-0.1.0-SNAPSHOT.jar"
pause
