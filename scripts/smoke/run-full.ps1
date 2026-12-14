<#
.SYNOPSIS
    Runs the full-pack smoke test (Smoke.java) with the newest installed JDK 21.

.DESCRIPTION
    Finds the newest "jdk-21*" folder under C:\Program Files\Java, runs scripts\smoke\Smoke.java against a running
    ATM10 server and writes the JSON report next to the world-setup file (or next to this script when no setup file
    is given). Exits with the smoke test's exit code: 0 passed, 1 failed, 2 wrong arguments; 3 when no JDK 21 is found.

.EXAMPLE
    .\scripts\smoke\run-full.ps1 -Url http://127.0.0.1:25599/mcp `
        -TokenFile C:\atm10-server\config\stevesmcp\token `
        -Setup C:\smoke\smoke-world3.txt
#>
param(
    [string]$Url = "http://127.0.0.1:25599/mcp",
    [Parameter(Mandatory = $true)][string]$TokenFile,
    [string]$Setup = "",
    [string]$Report = ""
)

$ErrorActionPreference = "Stop"

# "jdk-21.0.10" -> 21.0.10, "jdk-21" -> 21.0.0; anything odd sorts last.
function Get-JdkVersion([string]$name) {
    $parts = @(([regex]::Matches($name, '\d+')) | ForEach-Object { [int]$_.Value })
    while ($parts.Count -lt 3) { $parts += 0 }
    return [version]::new($parts[0], $parts[1], $parts[2])
}

$javaRoot = "C:\Program Files\Java"
$jdk = Get-ChildItem -Path $javaRoot -Directory -Filter "jdk-21*" -ErrorAction SilentlyContinue |
    Sort-Object { Get-JdkVersion $_.Name } -Descending |
    Select-Object -First 1
if ($null -eq $jdk) {
    [Console]::Error.WriteLine("No jdk-21* folder under $javaRoot. Install a JDK 21 there.")
    exit 3
}
$java = Join-Path $jdk.FullName "bin\java.exe"
if (-not (Test-Path $java)) {
    [Console]::Error.WriteLine("$java does not exist.")
    exit 3
}

$smoke = Join-Path $PSScriptRoot "Smoke.java"
if (-not (Test-Path $TokenFile)) {
    [Console]::Error.WriteLine("Token file not found: $TokenFile")
    exit 2
}

if ($Setup -ne "" -and -not (Test-Path $Setup)) {
    [Console]::Error.WriteLine("World-setup file not found: $Setup")
    exit 2
}

if ($Report -eq "") {
    $stamp = Get-Date -Format "yyyyMMdd-HHmmss"
    if ($Setup -ne "") {
        $setupItem = Get-Item $Setup
        $Report = Join-Path $setupItem.DirectoryName ("report-" + $setupItem.BaseName + "-" + $stamp + ".json")
    } else {
        $Report = Join-Path $PSScriptRoot ("report-" + $stamp + ".json")
    }
}

$smokeArgs = @($smoke, "--url", $Url, "--token-file", $TokenFile, "--out", $Report)
if ($Setup -ne "") {
    $smokeArgs += @("--world-setup", $Setup)
}

Write-Host "java:   $java"
Write-Host "report: $Report"
& $java @smokeArgs
$code = $LASTEXITCODE
Write-Host "smoke exit code: $code"
exit $code
