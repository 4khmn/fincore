# Generates k8s/fincore/values-local.secrets.yaml from the root .env file.
# Only the keys needed by the Kubernetes Secret are taken:
#   POSTGRES_USER, POSTGRES_PASSWORD, JWT_SECRET
# The output is gitignored (see .gitignore).
param(
    [string]$EnvFile = (Join-Path $PSScriptRoot "..\..\..\.env"),
    [string]$OutFile = (Join-Path $PSScriptRoot "..\values-local.secrets.yaml")
)

if (-not (Test-Path $EnvFile)) {
    throw "Env file not found: $EnvFile"
}

$wanted = @("POSTGRES_USER", "POSTGRES_PASSWORD", "JWT_SECRET", "GF_SECURITY_ADMIN_USER", "GF_SECURITY_ADMIN_PASSWORD")
$values = @{}

Get-Content $EnvFile | ForEach-Object {
    $line = $_.Trim()
    if (-not $line -or $line.StartsWith("#")) { return }
    $idx = $line.IndexOf("=")
    if ($idx -lt 1) { return }
    $key = $line.Substring(0, $idx).Trim()
    $val = $line.Substring($idx + 1).Trim()
    if ($val -match '^"(.*)"$' -or $val -match "^'(.*)'$") { $val = $Matches[1] }
    if ($wanted -contains $key) { $values[$key] = $val }
}

$missing = $wanted | Where-Object { -not $values.ContainsKey($_) }
if ($missing) {
    throw "Keys not found in ${EnvFile}: $($missing -join ', ')"
}

$lines = @(
    "# Generated from .env. DO NOT COMMIT!",
    "secrets:",
    "  data:"
)
foreach ($k in $wanted) {
    $lines += "    ${k}: " + ($values[$k] | ConvertTo-Json -Compress)
}

Set-Content -Path $OutFile -Value $lines -Encoding UTF8
Write-Host "Created: $OutFile"
