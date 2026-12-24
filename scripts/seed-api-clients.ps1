$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot/.."
try {
    & .\mvnw.cmd -pl core test-compile dependency:build-classpath "-Dmdep.outputFile=target/fp30-cp.txt" "-DincludeScope=test"
    if ($LASTEXITCODE -ne 0) { throw "Cannot prepare development tools." }
    $deps = (Get-Content -Raw core/target/fp30-cp.txt).Trim()
    & java -cp "core/target/test-classes;core/target/classes;$deps" ba.fitnesspromjena.core.service.LocalApiClients
    if ($LASTEXITCODE -ne 0) { throw "Local seed failed." }
} finally { Pop-Location }
