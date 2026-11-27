# Stop the Java4Shell check service started by run.ps1.
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
$pidFile = ".run/check.pid"
if (-not (Test-Path $pidFile)) { Write-Host "Not running (no $pidFile)"; exit 0 }
$procId = Get-Content $pidFile
if (Get-Process -Id $procId -ErrorAction SilentlyContinue) {
    Stop-Process -Id $procId
    Write-Host "Stopped PID $procId"
} else {
    Write-Host "PID $procId was not running"
}
Remove-Item $pidFile
