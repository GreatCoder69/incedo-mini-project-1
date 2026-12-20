param([switch]$Rebuild)
. "$PSScriptRoot/Common.ps1"
Set-LocalEnvironment
& "$PSScriptRoot/Setup-LocalDatabase.ps1"
$env:DEMO_INTEREST_SAMPLE = 'true'
try {
    $live = Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/system' -TimeoutSec 2
    if ($live.name -in 'InceVault', 'Northstar') { Write-Host 'InceVault is already running at http://127.0.0.1:8080'; return }
} catch { }
$jar = Join-Path $script:LocalRoot 'banking-local.jar'
if ($Rebuild -or -not (Test-Path -LiteralPath $jar)) { & "$PSScriptRoot/Build-Local.ps1" }
$java = Get-JavaRuntime
$process = Start-Process -FilePath $java -ArgumentList @('-Xms64m', '-Xmx320m', '-jar', "`"$jar`"") -WorkingDirectory $script:ProjectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $script:LocalRoot 'app.log') -RedirectStandardError (Join-Path $script:LocalRoot 'app-error.log')
$process.Id | Set-Content -LiteralPath (Join-Path $script:LocalRoot 'app.pid')
for ($attempt = 0; $attempt -lt 60; $attempt++) {
    Start-Sleep -Seconds 2
    $process.Refresh()
    if ($process.HasExited) { throw 'Application exited. Inspect .local/app.log and .local/app-error.log.' }
    try {
        $health = Invoke-RestMethod 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 2
        if ($health.status -eq 'UP') { Write-Host 'InceVault is ready: http://127.0.0.1:8080'; return }
    } catch { }
}
throw 'Startup took longer than expected. Inspect .local/app.log.'
