<#
.SYNOPSIS
  Starts every service jar in dependency order, waiting for each to be healthy.

.DESCRIPTION
  Order: infrastructure (docker compose) -> config-server -> discovery-server
         -> product (x2), inventory, order, notification, user -> api-gateway
         -> frontend dev server.
  Each service runs in the background; output goes to logs\<service>.log.

.EXAMPLE
  .\scripts\run-all.ps1               # build jars if missing, start everything
  .\scripts\run-all.ps1 -Build        # always rebuild first
  .\scripts\run-all.ps1 -NoInfra      # infrastructure is already running
  .\scripts\run-all.ps1 -NoFrontend   # backend only (also the default when Node.js is missing)
  .\scripts\run-all.ps1 -Stop         # stop the services started by this script
  If scripts are blocked: powershell -ExecutionPolicy Bypass -File .\scripts\run-all.ps1
#>
param(
    [switch]$Build,          # run "mvnw package -DskipTests" before starting
    [switch]$NoInfra,        # don't run "docker compose up -d"
    [switch]$SingleProduct,  # start one product-service instead of two
    [switch]$NoFrontend,     # don't start the React dev server
    [switch]$Stop,           # stop everything started by a previous run
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root
$logDir = Join-Path $root 'logs'
$pidFile = Join-Path $logDir 'pids.txt'
$onWindows = ($PSVersionTable.PSEdition -eq 'Desktop') -or $IsWindows

$modules = 'config-server', 'discovery-server', 'product-service', 'inventory-service',
           'order-service', 'notification-service', 'user-service', 'api-gateway'

# Java processes that run one of this project's jars. The recorded pids are not enough on Windows:
# "java" on the PATH can be a launcher that starts the real JVM as a child process. Stopping only
# the launcher leaves the JVM running, and it keeps its jar locked, so the next build fails.
function Get-JarProcessIds {
    if (-not $onWindows) { return }
    $jars = $modules | ForEach-Object { Join-Path $root "$_\target\$_.jar" }
    foreach ($proc in Get-CimInstance Win32_Process -Filter "Name = 'java.exe' OR Name = 'javaw.exe'") {
        foreach ($jar in $jars) {
            if ($proc.CommandLine -and
                $proc.CommandLine.IndexOf($jar, [StringComparison]::OrdinalIgnoreCase) -ge 0) { [int]$proc.ProcessId }
        }
    }
}

function Stop-All {
    $names = @{}
    if (Test-Path -LiteralPath $pidFile) {
        foreach ($line in Get-Content -LiteralPath $pidFile) {
            $name, $procId = $line -split '='
            # Windows reuses pids, so check that it is still one of ours.
            $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
            if ($proc -and $proc.ProcessName -in 'java', 'node') { $names[[int]$procId] = $name }
        }
    }
    foreach ($procId in Get-JarProcessIds) {
        if (-not $names.ContainsKey($procId)) { $names[$procId] = 'java' }
    }
    if ($names.Count -eq 0) { Write-Host 'No running services found.' }
    foreach ($procId in $names.Keys) {
        Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
        Write-Host "  stopped $($names[$procId]) (pid $procId)"
    }
    # The jars stay locked until the processes are really gone.
    foreach ($procId in $names.Keys) {
        Wait-Process -Id $procId -Timeout 15 -ErrorAction SilentlyContinue
        if (Get-Process -Id $procId -ErrorAction SilentlyContinue) {
            throw "Could not stop pid $procId. End it in Task Manager and try again."
        }
    }
    if (Test-Path -LiteralPath $pidFile) { Remove-Item -LiteralPath $pidFile }
}

if ($Stop) {
    Stop-All
    Write-Host 'Infrastructure is still running. Stop it with: docker compose down'
    return
}

# ------------------------------------------------------------------ prerequisites
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'java not found on PATH (JDK 17+ required).' }
$frontend = -not $NoFrontend
if ($frontend -and -not (Get-Command npm -ErrorAction SilentlyContinue)) {
    Write-Host 'npm not found on PATH, so the frontend is skipped (Node.js 22.22+ required).' -ForegroundColor Yellow
    $frontend = $false
}
if ((Test-Path -LiteralPath $pidFile) -or (Get-JarProcessIds)) {
    Write-Host 'Stopping the services from a previous run first.'
    Stop-All
}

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

function Start-Frontend {
    $dir = Join-Path $root 'frontend'
    $lock = Join-Path $dir 'package-lock.json'
    $installed = Join-Path $dir 'node_modules\.package-lock.json'
    # npm ci only when dependencies are missing or package-lock.json changed since the last install
    if (-not (Test-Path -LiteralPath $installed) -or
        (Get-Item -LiteralPath $lock).LastWriteTime -gt (Get-Item -LiteralPath $installed -Force).LastWriteTime) {
        Write-Host '  installing dependencies...'
        $npm = if ($onWindows) { 'npm.cmd' } else { 'npm' }
        Push-Location -LiteralPath $dir
        try { & $npm ci --no-audit --no-fund } finally { Pop-Location }
        if ($LASTEXITCODE -ne 0) { throw 'npm ci failed.' }
    }
    # node directly rather than "npm run dev", so that the recorded pid is the server itself
    $options = @{
        FilePath               = 'node'
        ArgumentList           = 'node_modules/vite/bin/vite.js'
        WorkingDirectory       = $dir
        RedirectStandardOutput = Join-Path $logDir 'frontend.log'
        RedirectStandardError  = Join-Path $logDir 'frontend.err.log'
        PassThru               = $true
    }
    if ($onWindows) { $options.WindowStyle = 'Hidden' }
    $proc = Start-Process @options
    Add-Content -LiteralPath $pidFile -Value "frontend=$($proc.Id)"
    Write-Host ("  started {0,-22} port {1}  pid {2}" -f 'frontend', 5173, $proc.Id)

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ($true) {
        if ($proc.HasExited) {
            Get-Content -LiteralPath (Join-Path $logDir 'frontend.err.log') -Tail 25
            throw 'frontend failed to start. See logs\frontend.err.log.'
        }
        try {
            Invoke-WebRequest -Uri 'http://localhost:5173' -UseBasicParsing -TimeoutSec 3 | Out-Null
            break
        } catch { }
        if ((Get-Date) -gt $deadline) { throw "frontend did not answer within $TimeoutSeconds s." }
        Start-Sleep -Seconds 1
    }
    Write-Host ("  healthy {0,-22} http://localhost:{1}" -f 'frontend', 5173) -ForegroundColor Green
}

$steps = if ($frontend) { 6 } else { 5 }

try {
    # ------------------------------------------------------------------ 1. infrastructure
    if (-not $NoInfra) {
        Write-Host "1/$steps Infrastructure (Vault, Postgres, RabbitMQ, Mailpit)"
        & docker compose up -d
        if ($LASTEXITCODE -ne 0) { throw 'docker compose up failed. Is Docker Desktop running? Use -NoInfra if you run the infrastructure yourself.' }
        Wait-Port 'Vault' 8200; Wait-Port 'Postgres' 5432; Wait-Port 'RabbitMQ' 5672
    }

    # ------------------------------------------------------------------ 2-5. services
    Write-Host "2/$steps Config Server"
    Start-Jar 'config-server' 'config-server' 8888
    Wait-Healthy 'config-server'

    Write-Host "3/$steps Service registry"
    Start-Jar 'discovery-server' 'discovery-server' 8761
    Wait-Healthy 'discovery-server'

    Write-Host "4/$steps Domain services"
    Start-Jar 'product-service' 'product-service' 8081
    if (-not $SingleProduct) { Start-Jar 'product-service-2' 'product-service' 8091 }
    Start-Jar 'inventory-service' 'inventory-service' 8083
    Start-Jar 'order-service' 'order-service' 8082
    Start-Jar 'notification-service' 'notification-service' 8084
    Start-Jar 'user-service' 'user-service' 8085
    Wait-Healthy @($started.Keys | Where-Object { $_ -notin 'config-server', 'discovery-server' })

    Write-Host "5/$steps API Gateway"
    Start-Jar 'api-gateway' 'api-gateway' 8080
    Wait-Healthy 'api-gateway'

    if ($frontend) {
        Write-Host "6/$steps Frontend"
        Start-Frontend
    }

} catch {
    Write-Host 'Startup failed; stopping the services that were started.' -ForegroundColor Yellow
    Stop-All
    throw
}

Write-Host ''
Write-Host 'All services are up.' -ForegroundColor Green
if ($frontend) { Write-Host '  Shop    : http://localhost:5173' }
Write-Host '  Gateway : http://localhost:8080/api/products'
Write-Host '  API docs: http://localhost:8080/swagger-ui.html'
Write-Host '  Eureka  : http://localhost:8761'
Write-Host '  Mail    : http://localhost:8025 (test inbox)'
Write-Host '  Logs    : logs\<service>.log'
Write-Host '  Stop    : .\scripts\run-all.ps1 -Stop'
Write-Host 'Give the gateway ~15 s to pick up all instances from Eureka before testing.'
