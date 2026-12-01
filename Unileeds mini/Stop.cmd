@echo off
setlocal
chcp 65001 >nul
set "CAMPUS_APP_JAR=%~dp0app\campus-hub.jar"
pushd "%~dp0"
for /f "delims=" %%D in ('powershell.exe -NoProfile -Command "$d = Get-Item -LiteralPath (Get-Location).Path; if ($d.LinkType -eq 'Junction') { @($d.Target)[0] }"') do set "CAMPUS_APP_JAR=%%D\app\campus-hub.jar"
popd
powershell.exe -NoProfile -Command "$jar = [IO.Path]::GetFullPath($env:CAMPUS_APP_JAR); $running = @(Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -and $_.CommandLine.IndexOf($jar,[StringComparison]::OrdinalIgnoreCase) -ge 0 }); if ($running.Count -eq 0) { Write-Output 'Unileeds mini is already stopped.' } else { foreach ($app in $running) { Stop-Process -Id $app.ProcessId -ErrorAction Stop }; Write-Output 'Unileeds mini stopped.' }"
