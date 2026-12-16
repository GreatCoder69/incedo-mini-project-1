. "$PSScriptRoot/Common.ps1"
$pidFile = Join-Path $script:LocalRoot 'app.pid'
$legacyJar = [IO.Path]::GetFullPath((Join-Path $script:ProjectRoot 'backend/target/banking-0.1.0.jar'))
$localJar = Join-Path $script:LocalRoot 'banking-local.jar'
# Windows Java launcher shims can create a child process with another PID. Match only this project's exact JAR.
$projectProcesses = Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" | Where-Object {
    $commandLine = $_.CommandLine -replace '/', '\'
    $commandLine.Contains('"' + $localJar + '"') -or $commandLine.Contains('"' + $legacyJar + '"')
}
foreach ($process in $projectProcesses) {
    Stop-Process -Id $process.ProcessId
    Wait-Process -Id $process.ProcessId -Timeout 15 -ErrorAction SilentlyContinue
}
if (Test-Path -LiteralPath $pidFile) { Remove-Item -LiteralPath $pidFile }
$pgCtl = Join-Path $script:LocalRoot 'postgres/bin/pg_ctl.exe'
if (Test-Path -LiteralPath $pgCtl) {
    & $pgCtl status -D (Join-Path $script:LocalRoot 'pgdata') *> $null
    if ($LASTEXITCODE -eq 0) { & $pgCtl stop -D (Join-Path $script:LocalRoot 'pgdata') -m fast -w; Assert-Exit 'Stop PostgreSQL' }
}
Write-Host 'Local services stopped. Database files were preserved.'
