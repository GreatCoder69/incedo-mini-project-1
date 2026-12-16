$ErrorActionPreference = 'Stop'
$script:ProjectRoot = Split-Path -Parent $PSScriptRoot
$script:LocalRoot = Join-Path $script:ProjectRoot '.local'
New-Item -ItemType Directory -Force -Path $script:LocalRoot | Out-Null

function Set-LocalEnvironment {
    $configPath = Join-Path $script:LocalRoot 'settings.json'
    if (-not (Test-Path -LiteralPath $configPath)) {
        $config = @{
            dbPassword = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
            adminPassword = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
            demoPassword = 'Northstar!2026'
        }
        $config | ConvertTo-Json | Set-Content -LiteralPath $configPath -Encoding utf8
    }
    $script:LocalSettings = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
    $env:DB_URL = 'jdbc:postgresql://127.0.0.1:55432/northstar'
    $env:DB_USER = 'northstar_app'
    $env:DB_PASSWORD = $script:LocalSettings.dbPassword
    $env:DEMO_ENABLED = 'true'
    $env:DEMO_PASSWORD = $script:LocalSettings.demoPassword
    $env:COOKIE_SECURE = 'false'
    $env:API_DOCS_ENABLED = 'true'
    $env:SERVER_ADDRESS = '127.0.0.1'
    $env:PORT = '8080'
}

function Assert-Exit([string]$operation) {
    if ($LASTEXITCODE -ne 0) { throw "$operation failed (exit $LASTEXITCODE)." }
}

function Invoke-ProjectMaven {
    # Prefer the installed Maven on Windows; the pinned wrapper is the portable fallback.
    if (Get-Command mvn.cmd -ErrorAction SilentlyContinue) { & mvn.cmd @args }
    else { & ./mvnw.cmd @args }
}

function Get-JavaRuntime {
    $previousErrorPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $javaHomeLine = & java.exe -XshowSettings:properties -version 2>&1 | Select-String '^\s*java.home\s*=' | Select-Object -First 1
    } finally { $ErrorActionPreference = $previousErrorPreference }
    if (-not $javaHomeLine) { throw 'Could not locate the installed Java runtime.' }
    $runtimeHome = ($javaHomeLine -split '=', 2)[1].Trim()
    return (Join-Path $runtimeHome 'bin/java.exe')
}
