param(
    [string]$AiProfile = "local-ollama"
)

$ErrorActionPreference = "Continue"
$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path

function Test-TcpPort {
    param([string]$TargetHost, [int]$Port, [int]$TimeoutMs = 1500)
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $iar = $client.BeginConnect($TargetHost, $Port, $null, $null)
        $success = $iar.AsyncWaitHandle.WaitOne($TimeoutMs, $false)
        if ($success) {
            $client.EndConnect($iar)
            $client.Close()
            return $true
        }
        $client.Close()
        return $false
    }
    catch {
        return $false
    }
}

function Wait-ForService {
    param([string]$Name, [int]$Port, [int]$MaxWaitSeconds = 120)
    Write-Host "Waiting for $Name on port $Port..." -ForegroundColor Yellow
    $elapsed = 0
    while ($elapsed -lt $MaxWaitSeconds) {
        if (Test-TcpPort -TargetHost "127.0.0.1" -Port $Port) {
            Write-Host "[OK] $Name is UP on port $Port!" -ForegroundColor Green
            return $true
        }
        Start-Sleep -Seconds 3
        $elapsed += 3
    }
    Write-Host "[WARN] Timed out waiting for $Name on port $Port. Continuing anyway..." -ForegroundColor Red
    return $false
}

function Start-SpringService {
    param([string]$Title, [string]$RelativeDir, [string]$EnvSetup = "")
    $fullPath = Join-Path $RootDir $RelativeDir
    if (-not (Test-Path $fullPath)) {
        Write-Host "[ERROR] Folder not found: $fullPath" -ForegroundColor Red
        return
    }
    $cmd = "Set-Location '$fullPath'; `$host.UI.RawUI.WindowTitle = '$Title'; $EnvSetup mvn spring-boot:run"
    Write-Host "Starting $Title..." -ForegroundColor Cyan
    Start-Process powershell -ArgumentList "-NoExit", "-Command", $cmd
}

Write-Host "=====================================================" -ForegroundColor Cyan
Write-Host "  BankTransfer Platform - Prerequisite Check" -ForegroundColor Cyan
Write-Host "=====================================================" -ForegroundColor Cyan

$mysqlUp = Test-TcpPort -TargetHost "127.0.0.1" -Port 3306
$mongoUp = Test-TcpPort -TargetHost "127.0.0.1" -Port 27017
$kafkaUp = Test-TcpPort -TargetHost "127.0.0.1" -Port 9092
$ollamaUp = Test-TcpPort -TargetHost "192.168.50.1" -Port 11434

Write-Host ("MySQL (3306)          : " + ($(if ($mysqlUp) { "RUNNING" } else { "NOT DETECTED (Required!)" }))) -ForegroundColor $(if ($mysqlUp) { "Green" } else { "Red" })
Write-Host ("MongoDB (27017)       : " + ($(if ($mongoUp) { "RUNNING" } else { "NOT DETECTED (Required!)" }))) -ForegroundColor $(if ($mongoUp) { "Green" } else { "Red" })
Write-Host ("Kafka (9092)          : " + ($(if ($kafkaUp) { "RUNNING" } else { "NOT DETECTED (Needed for Kafka Anomaly Triage)" }))) -ForegroundColor $(if ($kafkaUp) { "Green" } else { "Yellow" })
Write-Host ("Ollama (192.168.50.1) : " + ($(if ($ollamaUp) { "RUNNING" } else { "NOT DETECTED (Needed for local-ollama AI)" }))) -ForegroundColor $(if ($ollamaUp) { "Green" } else { "Yellow" })
Write-Host ""

if (-not $mysqlUp -or -not $mongoUp) {
    Write-Host "Please start MySQL and MongoDB first, then press Enter to continue or Ctrl+C to abort." -ForegroundColor Yellow
    Read-Host
}

Write-Host "=====================================================" -ForegroundColor Cyan
Write-Host "  Starting Microservices in Sequence Order" -ForegroundColor Cyan
Write-Host "=====================================================" -ForegroundColor Cyan

# 1. Eureka Discovery Server
Start-SpringService -Title "1. bank-eureka-server (8761)" -RelativeDir "bank-eureka-server\bank-eureka-server"
Wait-ForService -Name "bank-eureka-server" -Port 8761 -MaxWaitSeconds 90

# 2. Spring Cloud Config Server (reads config-repo/)
Start-SpringService -Title "2. bank-config-server (8888)" -RelativeDir "bank-config-server\bank-config-server"
Wait-ForService -Name "bank-config-server" -Port 8888 -MaxWaitSeconds 90

# 3. Transaction Service (MySQL + MongoDB + Kafka Producer)
Start-SpringService -Title "3. transaction-service (8082)" -RelativeDir "transaction-service\transaction-service"
Wait-ForService -Name "transaction-service" -Port 8082 -MaxWaitSeconds 120

# 4. Account Service (MySQL + MongoDB + UI)
Start-SpringService -Title "4. account-service (8081)" -RelativeDir "account-service\account-service"
Wait-ForService -Name "account-service" -Port 8081 -MaxWaitSeconds 120

# 5. AI Intelligence Service (RAG + Kafka Triage + Dispute Agent)
Start-SpringService -Title "5. ai-intelligence-service (8083)" -RelativeDir "ai-intelligence-service\ai-intelligence-service" -EnvSetup "`$env:SPRING_PROFILES_ACTIVE = '$AiProfile';"
Wait-ForService -Name "ai-intelligence-service" -Port 8083 -MaxWaitSeconds 120

# 6. API Gateway
Start-SpringService -Title "6. bank-gateway-service (8080)" -RelativeDir "bank-gateway-service\bank-gateway-service"
Wait-ForService -Name "bank-gateway-service" -Port 8080 -MaxWaitSeconds 90

Write-Host ""
Write-Host "=====================================================" -ForegroundColor Green
Write-Host "  All Services Started!" -ForegroundColor Green
Write-Host "  Open UI (via Gateway) : http://localhost:8080" -ForegroundColor White
Write-Host "  Open UI (Direct)      : http://localhost:8081" -ForegroundColor White
Write-Host "  Eureka Dashboard      : http://localhost:8761" -ForegroundColor White
Write-Host "=====================================================" -ForegroundColor Green
