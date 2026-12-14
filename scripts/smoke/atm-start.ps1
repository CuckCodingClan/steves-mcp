param([string]$Jar, [string]$ServerDir = 'C:\steves-mcp\atm10\server')
# Starts the ATM10 8.1 test server with Steve's MCP, detached from the SSH session (a scheduled task; a process
# started from SSH dies when the session closes), with exactly the arguments of the pack's run.bat.
# Output goes to console.log in the server dir.
$ErrorActionPreference = 'Stop'
$dir = $ServerDir
Set-Location $dir
# Stop a running test server first: a second start does nothing while the first still holds the port and the world,
# and the new jar would only be copied, not loaded.
$name = 'StevesMcpAtm10'
Stop-ScheduledTask -TaskName $name -ErrorAction SilentlyContinue
Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" | Where-Object { $_.CommandLine -like '*neoforge*' -and $_.CommandLine -like '*win_args*' } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
Start-Sleep -Seconds 3
Remove-Item (Join-Path $dir 'console.log') -ErrorAction SilentlyContinue
if ($Jar) {
    Get-ChildItem (Join-Path $dir 'mods') -Filter 'steves-mcp-*.jar' | Remove-Item
    Copy-Item $Jar (Join-Path $dir 'mods')
}
# Local only: no firewall prompt, no outside players.
$props = Join-Path $dir 'server.properties'
if (-not (Test-Path $props)) {
    "server-ip=127.0.0.1`r`nonline-mode=false`r`nmotd=steves-mcp test`r`nspawn-protection=0`r`n" | Out-File -Encoding ascii $props
}
$java = Join-Path (Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-21*' | Sort-Object Name -Descending | Select-Object -First 1).FullName 'bin\java.exe'
$cmd = Join-Path $dir 'run-test.cmd'
@"
@echo off
cd /d $dir
"$java" @user_jvm_args.txt @libraries/net/neoforged/neoforge/21.1.249/win_args.txt nogui > console.log 2>&1
"@ | Out-File -Encoding ascii $cmd
$name = 'StevesMcpAtm10'
Unregister-ScheduledTask -TaskName $name -Confirm:$false -ErrorAction SilentlyContinue
$action = New-ScheduledTaskAction -Execute 'cmd.exe' -Argument "/c `"$cmd`""
$settings = New-ScheduledTaskSettingsSet -ExecutionTimeLimit (New-TimeSpan -Hours 4) -AllowStartIfOnBatteries
Register-ScheduledTask -TaskName $name -Action $action -Settings $settings -User $env:USERNAME -RunLevel Limited -Force | Out-Null
Start-ScheduledTask -TaskName $name
Start-Sleep -Seconds 5
(Get-ScheduledTask -TaskName $name).State
