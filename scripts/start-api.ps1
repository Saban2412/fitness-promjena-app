$ErrorActionPreference = 'Stop'
foreach ($name in @('FP_DB_URL','FP_DB_USERNAME','FP_DB_PASSWORD')) {
    if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name))) {
        throw "Missing environment variable in this PowerShell session: $name"
    }
}
if (-not $env:FP_JWT_SECRET) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $env:FP_JWT_SECRET = [Convert]::ToBase64String($bytes)
    Write-Host "Generated temporary local JWT key for this shell."
}
$jar = @(Get-ChildItem -Path "$PSScriptRoot/../api/target/api-*-exec.jar" -File)
if ($jar.Count -ne 1) { throw "Run mvnw.cmd clean verify first." }
& java -jar $jar[0].FullName
if ($LASTEXITCODE -ne 0) { throw "API stopped with code $LASTEXITCODE" }
