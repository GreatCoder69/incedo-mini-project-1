. "$PSScriptRoot/Common.ps1"
Set-LocalEnvironment

function Get-AccountSnapshot {
    $session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $csrf = Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/auth/csrf' -WebSession $session
    $headers = @{ $csrf.headerName = $csrf.token }
    Invoke-WebRequest 'http://127.0.0.1:8080/api/v1/auth/login' -Method Post -WebSession $session -Headers $headers -Body @{ email = 'aarav@northstar.demo'; password = $env:DEMO_PASSWORD } -UseBasicParsing | Out-Null
    $accounts = Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/accounts' -WebSession $session
    # Include original creation timestamps; re-seeding deleted records would fail this comparison.
    return ($accounts | Sort-Object id | ConvertTo-Json -Depth 5 -Compress)
}

& "$PSScriptRoot/Start-Local.ps1"
$before = Get-AccountSnapshot
& "$PSScriptRoot/Stop-Local.ps1"
& "$PSScriptRoot/Start-Local.ps1"
$after = Get-AccountSnapshot
if ($before -ne $after) { throw 'Account records changed across the full service restart.' }
Write-Host 'PASS: accounts, identifiers, balances, statuses, and creation timestamps survived application and PostgreSQL restart.'
