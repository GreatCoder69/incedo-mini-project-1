. "$PSScriptRoot/Common.ps1"
Push-Location (Join-Path $script:ProjectRoot 'frontend')
try {
    if (-not (Test-Path -LiteralPath node_modules)) { & npm.cmd ci --no-audit --no-fund; Assert-Exit 'Install frontend dependencies' }
    & npm.cmd run build
    Assert-Exit 'Build Angular'
} finally { Pop-Location }
$staticPath = Join-Path $script:ProjectRoot 'backend/src/main/resources/static'
# Only generated assets under the fixed project directory are replaced.
$resolved = [IO.Path]::GetFullPath($staticPath)
$expected = [IO.Path]::GetFullPath((Join-Path $script:ProjectRoot 'backend/src/main/resources/static'))
if ($resolved -ne $expected -or -not $resolved.StartsWith($script:ProjectRoot, [StringComparison]::OrdinalIgnoreCase)) { throw 'Unsafe generated-assets path.' }
if (Test-Path -LiteralPath $resolved) { Remove-Item -LiteralPath $resolved -Recurse -Force }
New-Item -ItemType Directory -Force -Path $resolved | Out-Null
Get-ChildItem -LiteralPath (Join-Path $script:ProjectRoot 'frontend/dist/northstar/browser') | Copy-Item -Destination $resolved -Recurse -Force
Push-Location (Join-Path $script:ProjectRoot 'backend')
$buildPath = Join-Path $script:LocalRoot ('build-' + [Guid]::NewGuid().ToString('N'))
try {
    Invoke-ProjectMaven -B -ntp package '-DskipTests' "-Dbanking.build.directory=$buildPath"
    Assert-Exit 'Package backend'
    Copy-Item -LiteralPath (Join-Path $buildPath 'banking-0.1.0.jar') -Destination (Join-Path $script:LocalRoot 'banking-local.jar') -Force
} finally {
    Pop-Location
    $resolvedBuild = Resolve-Path -LiteralPath $buildPath -ErrorAction SilentlyContinue
    if ($resolvedBuild -and (Split-Path -Parent $resolvedBuild.Path) -eq $script:LocalRoot) {
        Remove-Item -LiteralPath $resolvedBuild.Path -Recurse -Force -ErrorAction SilentlyContinue
    }
}
Write-Host 'Built .local/banking-local.jar. Run Test-Local.ps1 for verification.'
