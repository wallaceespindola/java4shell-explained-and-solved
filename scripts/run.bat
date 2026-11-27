@echo off
rem Start the Java4Shell check service in a new window. Usage: scripts\run.bat [port]
setlocal
cd /d "%~dp0.."
set PORT=%1
if "%PORT%"=="" set PORT=8080
if not exist .run mkdir .run
start "java4shell-check" /min cmd /c "java examples\detect\Java4ShellCheck.java --serve %PORT% > .run\check.log 2>&1"
echo Started on http://localhost:%PORT% (GET /health, GET /check). Log: .run\check.log
echo Stop it with scripts\kill.bat
