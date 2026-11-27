# Start the Java4Shell check service in the background. Usage: .\scripts\run.ps1 [-Port 8080]
param([int]$Port = 8080)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
New-Item -ItemType Directory -Force -Path ".run" | Out-Null
$pidFile = ".run/check.pid"
if ((Test-Path $pidFile) -and (Get-Process -Id (Get-Content $pidFile) -ErrorAction SilentlyContinue)) {
    Write-Host "Already running (PID $(Get-Content $pidFile)). Stop it with .\scripts\kill.ps1"
    exit 0
}
$proc = Start-Process -FilePath "java" -ArgumentList "examples/detect/Java4ShellCheck.java", "--serve", $Port `
    -RedirectStandardOutput ".run/check.log" -RedirectStandardError ".run/check.err" -NoNewWindow -PassThru
$proc.Id | Set-Content $pidFile
Write-Host "Started PID $($proc.Id) on http://localhost:$Port (GET /health, GET /check). Log: .run/check.log"
