<#
.SYNOPSIS
    Builds Desktop Doctor into a portable, self-contained Windows app folder
    (bundles its own Java runtime -- nothing needs to be pre-installed on the
    target machine) and zips it up for distribution.

.DESCRIPTION
    Uses jpackage's "app-image" output type, which does NOT require the WiX
    Toolset (unlike --type exe/msi). Run this from anywhere; it resolves
    paths relative to the repo root.

.EXAMPLE
    ./packaging/windows/package.ps1
#>

$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..")
Set-Location $repoRoot

Write-Host "Building with Maven (compiles, tests, packages the jar, copies runtime deps)..."
& mvn -B clean package
if ($LASTEXITCODE -ne 0) { throw "Maven build failed." }

$version = (& mvn -q help:evaluate "-Dexpression=project.version" -DforceStdout).Trim()
if ([string]::IsNullOrWhiteSpace($version)) { throw "Could not determine project version from Maven." }
Write-Host "Packaging version $version"

$jpackageInput = Join-Path $repoRoot "target\jpackage-input"
$mainJar = "desktop-doctor-$version.jar"
Copy-Item (Join-Path $repoRoot "target\$mainJar") $jpackageInput -Force

$distDir = Join-Path $repoRoot "target\dist"
if (Test-Path $distDir) { Remove-Item $distDir -Recurse -Force }
New-Item -ItemType Directory -Path $distDir | Out-Null

$jpackageExe = Join-Path $env:JAVA_HOME "bin\jpackage.exe"
if (-not (Test-Path $jpackageExe)) {
    throw "jpackage.exe not found at '$jpackageExe'. Set JAVA_HOME to a JDK 14+ installation (jpackage ships with the JDK)."
}

Write-Host "Running jpackage (app-image, no installer/WiX needed)..."
& $jpackageExe `
    --type app-image `
    --name "Desktop Doctor" `
    --app-version $version `
    --vendor "Desktop Doctor Contributors" `
    --icon (Join-Path $repoRoot "packaging\windows\app.ico") `
    --input $jpackageInput `
    --main-jar $mainJar `
    --main-class com.desktopdoctor.app.Launcher `
    --dest $distDir
if ($LASTEXITCODE -ne 0) { throw "jpackage failed." }

$zipName = "DesktopDoctor-$version-windows-portable.zip"
$zipPath = Join-Path $distDir $zipName
$appFolder = Join-Path $distDir "Desktop Doctor"
Compress-Archive -Path $appFolder -DestinationPath $zipPath -Force

Write-Host ""
Write-Host "Done. Portable app folder: $appFolder"
Write-Host "Zipped for distribution:   $zipPath"
Write-Host "To run: unzip anywhere and launch 'Desktop Doctor.exe' inside it -- no separate Java install needed."
