param([string]$Root = 'C:\steves-mcp\atm10')
# Unpacks the ATM10 8.1 server pack and installs NeoForge, without starting the game. Output: C:\steves-mcp\atm10\setup.log
$ErrorActionPreference = 'Continue'
$root = $Root
$log = Join-Path $root 'setup.log'
"start $(Get-Date -Format o)" | Out-File -Encoding utf8 $log
$hash = (Get-FileHash -Algorithm SHA1 (Join-Path $root 'server-pack.zip')).Hash.ToLower()
"sha1=$hash" | Out-File -Append -Encoding utf8 $log
$srv = Join-Path $root 'server'
if (-not (Test-Path $srv)) {
    New-Item -ItemType Directory -Force $srv | Out-Null
    tar -xf (Join-Path $root 'server-pack.zip') -C $srv 2>&1 | Out-File -Append -Encoding utf8 $log
}
# The zip may contain one top-level folder; find the folder with startserver.bat.
$start = Get-ChildItem -Path $srv -Recurse -Filter startserver.bat -Depth 2 | Select-Object -First 1
"startserver=$($start.FullName)" | Out-File -Append -Encoding utf8 $log
$dir = $start.DirectoryName
Set-Location $dir
$java = Join-Path (Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-21*' | Sort-Object Name -Descending | Select-Object -First 1).FullName 'bin\java.exe'
if (-not (Test-Path (Join-Path $dir 'libraries'))) {
    & $java -jar neoforge-21.1.249-installer.jar --installServer 2>&1 | Select-Object -Last 5 | Out-File -Append -Encoding utf8 $log
}
"eula=true" | Out-File -Encoding ascii (Join-Path $dir 'eula.txt')
"dir=$dir" | Out-File -Append -Encoding utf8 $log
"mods=$((Get-ChildItem (Join-Path $dir 'mods') -Filter *.jar).Count)" | Out-File -Append -Encoding utf8 $log
"done $(Get-Date -Format o)" | Out-File -Append -Encoding utf8 $log
