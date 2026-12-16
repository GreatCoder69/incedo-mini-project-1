param([string]$JarPath, [switch]$BrowserOnly)
. "$PSScriptRoot/Common.ps1"
Set-LocalEnvironment
& "$PSScriptRoot/Setup-LocalDatabase.ps1"
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:55432/northstar_test'
if (-not $BrowserOnly) {
    Push-Location (Join-Path $script:ProjectRoot 'backend')
    try { Invoke-ProjectMaven -B -ntp test '-Dbank.interest.automatic=false' '-Dbank.demo.interest-sample=false'; Assert-Exit 'Backend tests' } finally { Pop-Location }
}
if (-not $JarPath) { $JarPath = Join-Path $script:LocalRoot 'banking-local.jar' }
$jar = (Resolve-Path -LiteralPath $JarPath).Path
$env:PORT = '8081'
$env:BASE_URL = 'http://127.0.0.1:8081'
$previousAttemptLimit = $env:BANK_AUTH_ATTEMPTS_PER_MINUTE
$env:BANK_AUTH_ATTEMPTS_PER_MINUTE = '60'
$process = Start-Process -FilePath (Get-JavaRuntime) -ArgumentList @('-Xms64m', '-Xmx320m', '-Dbank.interest.automatic=false', '-Dbank.demo.interest-sample=false', '-jar', "`"$jar`"") `
    -WorkingDirectory $script:ProjectRoot -WindowStyle Hidden -PassThru `
    -RedirectStandardOutput (Join-Path $script:LocalRoot 'browser-test-app.log') `
    -RedirectStandardError (Join-Path $script:LocalRoot 'browser-test-app-error.log')
try {
    $ready = $false
    for ($attempt = 0; $attempt -lt 40; $attempt++) {
        Start-Sleep -Seconds 1
        if ($process.HasExited) { throw 'Test application exited. Inspect .local/browser-test-app.log.' }
        try {
            $health = Invoke-RestMethod "$env:BASE_URL/actuator/health" -TimeoutSec 2
            $ready = $health.status -eq 'UP'
        } catch { }
        if ($ready) { break }
    }
    if (-not $ready) { throw 'Test application did not become ready.' }
    Push-Location (Join-Path $script:ProjectRoot 'frontend')
    try { & npm.cmd run test:e2e; Assert-Exit 'Browser tests' } finally { Pop-Location }
} finally {
    if (-not $process.HasExited) {
        Stop-Process -InputObject $process
        Wait-Process -InputObject $process -Timeout 15 -ErrorAction SilentlyContinue
    }
    Remove-Item Env:BASE_URL -ErrorAction SilentlyContinue
    $env:BANK_AUTH_ATTEMPTS_PER_MINUTE = $previousAttemptLimit
    Set-LocalEnvironment
}
