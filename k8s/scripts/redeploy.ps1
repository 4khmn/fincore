# Local Kubernetes redeploy helper for FinCore (Docker Desktop).
#
# Usage:
#   .\k8s\scripts\redeploy.ps1                     # rebuild all 5 services + restart
#   .\k8s\scripts\redeploy.ps1 identity-service    # rebuild + restart one service
#   .\k8s\scripts\redeploy.ps1 -HelmOnly           # apply chart/values changes via helm
#
# Code changes: rebuild image with the same tag (fincore-<name>:latest) and
# restart the Deployment so kubelet picks up the fresh local image.
# Chart/values changes: run with -HelmOnly (helm upgrade).
param(
    [string[]]$Service = @(),
    [switch]$HelmOnly
)

$ErrorActionPreference = "Stop"

$root = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
Set-Location $root

$allServices = @(
    "api-gateway",
    "identity-service",
    "ledger-service",
    "transfer-service",
    "scheduler-service"
)

function Get-HelmPath {
    $cmd = Get-Command helm -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidate = Join-Path $env:LOCALAPPDATA "Microsoft\WinGet\Packages\Helm.Helm_Microsoft.Winget.Source_8wekyb3d8bbwe\windows-amd64\helm.exe"
    if (Test-Path $candidate) { return $candidate }

    throw "helm not found. Install it or add it to PATH."
}

if ($HelmOnly) {
    $helm = Get-HelmPath
    $secretFile = Join-Path $root "k8s\fincore\values-local.secrets.yaml"
    if (-not (Test-Path $secretFile)) {
        throw "Missing $secretFile. Generate it first: powershell -File .\k8s\fincore\scripts\secret-values-from-env.ps1"
    }

    Write-Host "Applying Helm release fincore..."
    & $helm upgrade --install fincore .\k8s\fincore -n fincore --create-namespace `
        -f .\k8s\fincore\values-local.yaml `
        -f $secretFile `
        --wait --timeout 6m
    exit $LASTEXITCODE
}

if ($Service.Count -eq 0) {
    $Service = $allServices
}

foreach ($svc in $Service) {
    if ($allServices -notcontains $svc) {
        throw "Unknown service '$svc'. Available: $($allServices -join ', ')"
    }
}

foreach ($svc in $Service) {
    Write-Host "Building fincore-${svc}:latest ..."
    docker build -f "$svc\Dockerfile" -t "fincore-${svc}:latest" .
    if ($LASTEXITCODE -ne 0) {
        throw "docker build failed for $svc"
    }
}

foreach ($svc in $Service) {
    Write-Host "Restarting deployment/$svc ..."
    kubectl rollout restart "deploy/$svc" -n fincore
    if ($LASTEXITCODE -ne 0) {
        throw "kubectl rollout restart failed for $svc"
    }
}

foreach ($svc in $Service) {
    kubectl rollout status "deploy/$svc" -n fincore --timeout=180s
    if ($LASTEXITCODE -ne 0) {
        throw "deployment $svc did not become ready"
    }
}

kubectl get pods -n fincore
