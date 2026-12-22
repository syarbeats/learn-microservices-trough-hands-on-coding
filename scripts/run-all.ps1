<#
.SYNOPSIS
  Starts every service jar in dependency order, waiting for each to be healthy.

.DESCRIPTION
  Order: infrastructure (docker compose) -> config-server -> discovery-server
         -> product (x2), inventory, order, notification -> api-gateway.
  Each service runs in the background; output goes to logs\<service>.log.

.EXAMPLE
  .\scripts\run-all.ps1               # build jars if missing, start everything
  .\scripts\run-all.ps1 -Build        # always rebuild first
  .\scripts\run-all.ps1 -NoInfra      # infrastructure is already running
  .\scripts\run-all.ps1 -Stop         # stop the services started by this script
  If scripts are blocked: powershell -ExecutionPolicy Bypass -File .\scripts\run-all.ps1
#>
param(
    [switch]$Build,          # run "mvnw package -DskipTests" before starting
    [switch]$NoInfra,        # don't run "docker compose up -d"
    [switch]$SingleProduct,  # start one product-service instead of two
    [switch]$Stop,           # stop everything started by a previous run
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root
$logDir = Join-Path $root 'logs'
$pidFile = Join-Path $logDir 'pids.txt'
$onWindows = ($PSVersionTable.PSEdition -eq 'Desktop') -or $IsWindows

function Stop-All {
    if (-not (Test-Path -LiteralPath $pidFile)) { Write-Host 'Nothing to stop (no logs\pids.txt).'; return }
    foreach ($line in Get-Content -LiteralPath $pidFile) {
        $name, $procId = $line -split '='
        $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
        if ($proc) { Stop-Process -Id $procId -Force; Write-Host "  stopped $name (pid $procId)" }
    }
    Remove-Item -LiteralPath $pidFile
}

if ($Stop) {
    Stop-All
    Write-Host 'Infrastructure is still running. Stop it with: docker compose down'
    return
}

# ------------------------------------------------------------------ prerequisites
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'java not found on PATH (JDK 17+ required).' }
if (Test-Path -LiteralPath $pidFile) {
    Write-Host 'Services from a previous run are still recorded; stopping them first.'
    Stop-All
}

$modules = 'config-server', 'discovery-server', 'product-service', 'inventory-service',
           'order-service', 'notification-service', 'api-gateway'
$missing = $modules | Where-Object { -not (Test-Path -LiteralPath "$_\target\$_.jar") }
if ($Build -or $missing) {
    Write-Host 'Building jars...'
    $mvn = if (Test-Path -LiteralPath '.mvn\wrapper\maven-wrapper.properties') { if ($onWindows) { '.\mvnw.cmd' } else { './mvnw' } } else { 'mvn' }
    & $mvn -q -B package -DskipTests
    if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
}

New-Item -ItemType Directory -Force -Path $logDir | Out-Null

# ------------------------------------------------------------------ helpers
function Wait-Port([string]$Name, [int]$Port) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        $client = New-Object System.Net.Sockets.TcpClient
        try { $client.Connect('localhost', $Port); return } catch { Start-Sleep -Seconds 2 } finally { $client.Dispose() }
    }
    throw "$Name did not open port $Port within $TimeoutSeconds s."
}

$started = @{}

function Start-Jar([string]$Name, [string]$Module, [int]$Port) {
    $jar = Join-Path $root "$Module\target\$Module.jar"
    $javaArgs = @('-jar', "`"$jar`"", "--server.port=$Port")
    $options = @{
        FilePath               = 'java'
        ArgumentList           = $javaArgs
        WorkingDirectory       = $root
        RedirectStandardOutput = Join-Path $logDir "$Name.log"
        RedirectStandardError  = Join-Path $logDir "$Name.err.log"
        PassThru               = $true
    }
    if ($onWindows) { $options.WindowStyle = 'Hidden' }
    $proc = Start-Process @options
    Add-Content -LiteralPath $pidFile -Value "$Name=$($proc.Id)"
    $started[$Name] = @{ Process = $proc; Port = $Port }
    Write-Host ("  started {0,-22} port {1}  pid {2}" -f $Name, $Port, $proc.Id)
}

function Wait-Healthy([string[]]$Names) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $pending = [System.Collections.Generic.List[string]]$Names
    while ($pending.Count -gt 0) {
        foreach ($name in @($pending)) {
            $svc = $started[$name]
            if ($svc.Process.HasExited) {
                Write-Host "`n$name exited. Last lines of logs\$name.log:" -ForegroundColor Red
                Get-Content -LiteralPath (Join-Path $logDir "$name.log") -Tail 25
                throw "$name failed to start."
            }
            try {
                $health = Invoke-RestMethod -Uri "http://localhost:$($svc.Port)/actuator/health" -TimeoutSec 3
                if ($health.status -eq 'UP') {
                    Write-Host ("  healthy {0,-22} http://localhost:{1}" -f $name, $svc.Port) -ForegroundColor Green
                    [void]$pending.Remove($name)
                }
            } catch { }
        }
        if ($pending.Count -eq 0) { break }
        if ((Get-Date) -gt $deadline) { throw "Not healthy after $TimeoutSeconds s: $($pending -join ', '). See the logs folder." }
        Start-Sleep -Seconds 2
    }
}

try {
    # ------------------------------------------------------------------ 1. infrastructure
    if (-not $NoInfra) {
        Write-Host '1/5 Infrastructure (Vault, Postgres, RabbitMQ)'
        & docker compose up -d
        if ($LASTEXITCODE -ne 0) { throw 'docker compose up failed. Is Docker Desktop running? Use -NoInfra if you run the infrastructure yourself.' }
        Wait-Port 'Vault' 8200; Wait-Port 'Postgres' 5432; Wait-Port 'RabbitMQ' 5672
    }

    # ------------------------------------------------------------------ 2-5. services
    Write-Host '2/5 Config Server'
    Start-Jar 'config-server' 'config-server' 8888
    Wait-Healthy 'config-server'

    Write-Host '3/5 Service registry'
    Start-Jar 'discovery-server' 'discovery-server' 8761
    Wait-Healthy 'discovery-server'

    Write-Host '4/5 Domain services'
    Start-Jar 'product-service' 'product-service' 8081
    if (-not $SingleProduct) { Start-Jar 'product-service-2' 'product-service' 8091 }
    Start-Jar 'inventory-service' 'inventory-service' 8083
    Start-Jar 'order-service' 'order-service' 8082
    Start-Jar 'notification-service' 'notification-service' 8084
    Wait-Healthy @($started.Keys | Where-Object { $_ -notin 'config-server', 'discovery-server' })

    Write-Host '5/5 API Gateway'
    Start-Jar 'api-gateway' 'api-gateway' 8080
    Wait-Healthy 'api-gateway'

} catch {
    Write-Host 'Startup failed; stopping the services that were started.' -ForegroundColor Yellow
    Stop-All
    throw
}

Write-Host ''
Write-Host 'All services are up.' -ForegroundColor Green
Write-Host '  Gateway : http://localhost:8080/api/products'
Write-Host '  Eureka  : http://localhost:8761'
Write-Host '  Logs    : logs\<service>.log'
Write-Host '  Stop    : .\scripts\run-all.ps1 -Stop'
Write-Host 'Give the gateway ~15 s to pick up all instances from Eureka before testing.'
