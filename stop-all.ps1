# Stops the services started by start-all.ps1.
$pidFile = "$PSScriptRoot\logs\pids.txt"
if (Test-Path $pidFile) {
    Get-Content $pidFile | ForEach-Object { Stop-Process -Id ([int]$_) -Force -ErrorAction SilentlyContinue }
    Remove-Item $pidFile
    Write-Host "Stopped."
} else {
    Write-Host "No pid file found - nothing to stop."
}
