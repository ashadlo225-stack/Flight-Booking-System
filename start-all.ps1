# Starts every backend service (jar) in dependency order and waits for each port.
# Prerequisites: Java 17, MySQL + RabbitMQ running (docker compose up -d), .env created from .env.example.
# Usage:  .\start-all.ps1            (builds jars first if they are missing)
#         .\start-all.ps1 -Rebuild   (force rebuild)
param([switch]$Rebuild)

$root = $PSScriptRoot
Set-Location $root

if (-not (Test-Path "$root\.env")) {
    Write-Host "Missing .env - run:  Copy-Item .env.example .env   (then edit the values)" -ForegroundColor Red
    exit 1
}

# Load .env into this process (child java processes inherit it)
Get-Content "$root\.env" | Where-Object { $_ -match '^\s*[^#=\s]+=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2
    Set-Item -Path "Env:$($k.Trim())" -Value $v.Trim()
}

# name, port
$services = @(
    @('eureka-server', 8761), @('api-gateway', 8080), @('auth-service', 8081),
    @('fare-service', 8085), @('seat-service', 8086), @('search-service', 8083),
    @('flight-service', 8082), @('booking-service', 8084), @('payment-service', 8087),
    @('invoice-service', 8088), @('notification-service', 8089), @('checkin-service', 8090),
    @('profile-service', 8091), @('flight-tracking-service', 8092)
)

$missing = $services | Where-Object { -not (Test-Path "$root\$($_[0])\target\$($_[0])-1.0.0.jar") }
if ($Rebuild -or $missing) {
    Write-Host "Building jars (tests skipped)..." -ForegroundColor Cyan
    & "$root\mvnw.cmd" -B -q clean package -DskipTests
    if ($LASTEXITCODE -ne 0) { Write-Host "Build failed" -ForegroundColor Red; exit 1 }
}

New-Item -ItemType Directory -Force "$root\logs" | Out-Null
$pidFile = "$root\logs\pids.txt"
Remove-Item $pidFile -ErrorAction SilentlyContinue

foreach ($s in $services) {
    $name, $port = $s
    if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
        Write-Host "$name already listening on $port - skipped" -ForegroundColor Yellow
        continue
    }
    $p = Start-Process java -ArgumentList '-Xms64m', '-Xmx192m', '-XX:+UseSerialGC', '-jar', "$root\$name\target\$name-1.0.0.jar" `
        -WorkingDirectory "$root\$name" -RedirectStandardOutput "$root\logs\$name.log" -RedirectStandardError "$root\logs\$name.err.log" `
        -PassThru -WindowStyle Hidden
    Add-Content $pidFile $p.Id
    Write-Host -NoNewline "Starting $name on $port "
    $up = $false
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep 2
        if ($p.HasExited) { break }
        if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) { $up = $true; break }
        Write-Host -NoNewline "."
    }
    if ($up) { Write-Host " up" -ForegroundColor Green }
    else { Write-Host " FAILED - see logs\$name.log / $name.err.log" -ForegroundColor Red }
}

Write-Host "`nBackend started. Eureka: http://localhost:8761  Gateway: http://localhost:8080"
Write-Host "Frontend:  cd frontend; npm install; npm start   ->  http://localhost:4200"
Write-Host "Stop all:  .\stop-all.ps1"
