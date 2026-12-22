@echo off
title PrintFlow Print Agent
echo ============================================
echo   PrintFlow Windows Print Agent
echo ============================================
echo.

set "JAR_FILE=%~dp0printflow-agent-0.1.0-SNAPSHOT.jar"
if not exist "%JAR_FILE%" if exist "%~dp0target\printflow-agent-0.1.0-SNAPSHOT.jar" set "JAR_FILE=%~dp0target\printflow-agent-0.1.0-SNAPSHOT.jar"

if "%PRINTFLOW_SERVER_URL%"=="" set "PRINTFLOW_SERVER_URL=https://printflow-6rtb.onrender.com"

if not exist "%JAR_FILE%" (
    echo Downloading PrintFlow Print Agent from %PRINTFLOW_SERVER_URL% ...
    curl -L --fail -o "%JAR_FILE%" "%PRINTFLOW_SERVER_URL%/api/v1/public/agent/download/printflow-agent-0.1.0-SNAPSHOT.jar"
    if errorlevel 1 (
        echo.
        echo [ERROR] Could not download printflow-agent-0.1.0-SNAPSHOT.jar.
        echo Check your internet connection and re-run.
        pause
        exit /b 1
    )
    echo Download complete!
    echo.
)

java -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java 21+ is not installed on this PC.
    echo Download Java 21 from https://adoptium.net/ and re-run.
    pause
    exit /b 1
)

if "%PRINTFLOW_AGENT_CODE%"=="" (
    set /p PRINTFLOW_AGENT_CODE="Agent Code (e.g. AG-XXXXXX): "
)
if "%PRINTFLOW_AGENT_API_KEY%"=="" (
    set /p PRINTFLOW_AGENT_API_KEY="Agent API Key (pfa_...): "
)

echo.
echo Connecting to %PRINTFLOW_SERVER_URL% ...
java -jar "%JAR_FILE%"
pause
