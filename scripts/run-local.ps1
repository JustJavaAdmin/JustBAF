param([switch]$ServicesOnly)
$ErrorActionPreference = 'Stop'
$repositoryRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $repositoryRoot
$environmentFile = Join-Path $repositoryRoot '.env'
if (-not (Test-Path -LiteralPath $environmentFile)) {
    throw 'Copy .env.example to .env and set the three local-only secrets before starting.'
}
foreach ($line in Get-Content -LiteralPath $environmentFile) {
    if ($line -match '^([A-Z][A-Z0-9_]*)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1],$Matches[2],'Process')
    }
}
foreach ($required in @('LOCAL_DB_PASSWORD','LOCAL_OIDC_SECRET','KEYCLOAK_ADMIN_PASSWORD')) {
    $value = [Environment]::GetEnvironmentVariable($required,'Process')
    if ([string]::IsNullOrWhiteSpace($value) -or $value.StartsWith('replace-with-')) {
        throw "Set $required to a local-only secret in .env."
    }
}
& {
    # Compose writes ordinary progress to stderr; Windows PowerShell must use the exit code.
    $ErrorActionPreference = 'Continue'
    docker compose up -d --wait postgres keycloak
    if ($LASTEXITCODE -ne 0) {throw 'Local service startup failed. Check Docker and port availability.'}
}
# pg_isready checks server readiness, not that the selected database can be opened.
& {
    $ErrorActionPreference = 'Continue'
    $databaseProbe = docker compose exec -T postgres psql -U justbaf -d justbaf -v ON_ERROR_STOP=1 -Atc 'select 1' 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw 'The Docker PostgreSQL server is running, but its justbaf database cannot be opened. Inspect the existing volume and database setup; do not delete the volume. See README.md: Database does not exist.'
    }
    if (($databaseProbe -join '').Trim() -ne '1') {throw 'The local PostgreSQL database verification returned an unexpected result.'}
}
if (-not $ServicesOnly) {
    # A running Keycloak container is not yet an OIDC-ready server after realm import.
    $identityReady = $false
    $identityDeadline = [DateTime]::UtcNow.AddSeconds(60)
    Write-Output 'Waiting for the local OIDC discovery endpoint...'
    while ([DateTime]::UtcNow -lt $identityDeadline) {
        try {
            $discovery = Invoke-WebRequest 'http://localhost:8081/realms/justbaf/.well-known/openid-configuration' -UseBasicParsing -TimeoutSec 3
            if ($discovery.StatusCode -eq 200) { $identityReady = $true; break }
        } catch { Start-Sleep -Seconds 2 }
    }
    if (-not $identityReady) { throw 'Local Keycloak is not ready. Check docker compose logs keycloak and retry.' }
    $ErrorActionPreference = 'Continue'
    & ./mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
    if ($LASTEXITCODE -ne 0) {throw 'Application startup failed.'}
}
