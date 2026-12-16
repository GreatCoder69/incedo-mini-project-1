. "$PSScriptRoot/Common.ps1"
Set-LocalEnvironment
$pgRoot = Join-Path $script:LocalRoot 'postgres'
$pgBin = Join-Path $pgRoot 'bin'
$dataPath = Join-Path $script:LocalRoot 'pgdata'

if (-not (Test-Path -LiteralPath (Join-Path $pgBin 'pg_ctl.exe'))) {
    Write-Host 'Downloading project-local PostgreSQL 17.12 (no system installation)...'
    $archive = Join-Path $script:LocalRoot 'postgres-binaries.jar'
    Invoke-WebRequest 'https://repo.maven.apache.org/maven2/io/zonky/test/postgres/embedded-postgres-binaries-windows-amd64/17.12.0/embedded-postgres-binaries-windows-amd64-17.12.0.jar' -OutFile $archive
    $expected = 'BEBADBE868ED53ADB1C12033A381E41005915205EA9FEDAA2349F5467FA7016B'
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $expected) { throw 'PostgreSQL archive checksum did not match.' }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($archive)
    try {
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('postgres-windows-x86_64.txz'), (Join-Path $script:LocalRoot 'postgres.txz'), $true)
    } finally { $zip.Dispose() }
    New-Item -ItemType Directory -Force -Path $pgRoot | Out-Null
    & tar -xf (Join-Path $script:LocalRoot 'postgres.txz') -C $pgRoot
    Assert-Exit 'Extract PostgreSQL'
}
if (-not (Test-Path -LiteralPath (Join-Path $dataPath 'PG_VERSION'))) {
    $pwFile = Join-Path $script:LocalRoot 'init-password.tmp'
    try {
        $script:LocalSettings.adminPassword | Set-Content -LiteralPath $pwFile -Encoding ascii
        & (Join-Path $pgBin 'initdb.exe') -D $dataPath -U postgres -A scram-sha-256 --pwfile=$pwFile --encoding=UTF8 --locale=C
        Assert-Exit 'Initialize PostgreSQL'
    } finally { if (Test-Path -LiteralPath $pwFile) { Remove-Item -LiteralPath $pwFile } }
}
& (Join-Path $pgBin 'pg_ctl.exe') status -D $dataPath *> $null
if ($LASTEXITCODE -ne 0) {
    & (Join-Path $pgBin 'pg_ctl.exe') start -D $dataPath -l (Join-Path $script:LocalRoot 'postgres.log') -o '-p 55432 -h 127.0.0.1' -w
    Assert-Exit 'Start PostgreSQL'
}
$jdbcDriver = Join-Path $script:LocalRoot 'postgresql.jar'
if (-not (Test-Path -LiteralPath $jdbcDriver)) {
    Invoke-WebRequest 'https://repo.maven.apache.org/maven2/org/postgresql/postgresql/42.7.14/postgresql-42.7.14.jar' -OutFile $jdbcDriver
}
$env:POSTGRES_ADMIN_PASSWORD = $script:LocalSettings.adminPassword
try {
    & java.exe -cp $jdbcDriver (Join-Path $PSScriptRoot 'DatabaseSetup.java')
    Assert-Exit 'Create database and application role'
} finally { Remove-Item Env:POSTGRES_ADMIN_PASSWORD -ErrorAction SilentlyContinue }
Write-Host 'PostgreSQL is ready on 127.0.0.1:55432. Data stays in .local/pgdata.'
