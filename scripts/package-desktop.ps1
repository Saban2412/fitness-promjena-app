$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot

$desktopTarget = Join-Path $projectRoot "desktop" "target"

$inputDirectory = Join-Path $desktopTarget "jpackage-input"

$outputDirectory = Join-Path $desktopTarget "distribution"

$desktopJar = Join-Path $desktopTarget "desktop.jar"

$appName = "FitnessPromjena"

$mainClass = "ba.fitnesspromjena.desktop.Launcher"

if (-not (Test-Path $desktopJar)) {
    throw "desktop.jar was not found. Run Maven build first."
}

if (-not (Test-Path $inputDirectory)) {
    throw "Runtime dependencies directory was not found."
}

$applicationDirectory = Join-Path $outputDirectory $appName

if (Test-Path $applicationDirectory) {
    throw "Distribution already exists. Run Maven clean verify first."
}

New-Item `
    -ItemType Directory `
    -Path $outputDirectory `
    -Force | Out-Null

Copy-Item `
    -Path $desktopJar `
    -Destination $inputDirectory `
    -Force

Write-Host "Creating Fitness Promjena desktop package..."

$jpackageArguments = @(
    "--type", "app-image",
    "--name", $appName,
    "--input", $inputDirectory,
    "--dest", $outputDirectory,
    "--main-jar", "desktop.jar",
    "--main-class", $mainClass,
    "--vendor", "Fitness Promjena",
    "--app-version", "0.1.0"
)

& jpackage @jpackageArguments

if ($LASTEXITCODE -ne 0) {
    throw "JPackage failed with exit code $LASTEXITCODE."
}

if ($IsLinux) {
    $executable = Join-Path $applicationDirectory "bin" $appName
    $runtimePath = Join-Path $applicationDirectory "lib" "runtime" "lib" "server" "libjvm.so"
}
else {
    $executable = Join-Path $applicationDirectory "$appName.exe"
    $runtimePath = Join-Path $applicationDirectory "runtime" "bin" "server" "jvm.dll"
}

if (-not (Test-Path $executable)) {
    throw "The application executable was not generated."
}

if (-not (Test-Path $runtimePath)) {
    throw "The bundled Java runtime is missing."
}

Write-Host "Desktop package created successfully."

Write-Host $applicationDirectory