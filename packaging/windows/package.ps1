<#
.SYNOPSIS
    Builds Desktop Doctor into a portable, self-contained Windows app folder
    (bundles its own Java runtime -- nothing needs to be pre-installed on the
    target machine) and zips it up for distribution. If the WiX Toolset is
    installed, also builds a German Setup .exe installer for the host computer.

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
    --add-launcher "Desktop Doctor Techniker=$(Join-Path $repoRoot 'packaging\windows\technician-launcher.properties')" `
    --dest $distDir
if ($LASTEXITCODE -ne 0) { throw "jpackage failed." }

$zipName = "DesktopDoctor-$version-windows-portable.zip"
$zipPath = Join-Path $distDir $zipName
$appFolder = Join-Path $distDir "Desktop Doctor"
Compress-Archive -Path $appFolder -DestinationPath $zipPath -Force

Write-Host ""
Write-Host "Done. Portable app folder: $appFolder"
Write-Host "Zipped for distribution:   $zipPath"
Write-Host "To run: unzip anywhere and launch 'Desktop Doctor.exe' (host, German UI) or 'Desktop Doctor Techniker.exe' (technician console) -- no separate Java install needed."

# ---------------------------------------------------------------------------------------------
# Optional: German Windows installer (Setup .exe) for the host computer. Needs the WiX Toolset:
#   dotnet tool install --global wix --version 5.0.2
#   wix extension add -g WixToolset.Util.wixext/5.0.2
#   wix extension add -g WixToolset.UI.wixext/5.0.2
# (WiX 3's candle/light on PATH also work.) Skipped with a note if WiX is not installed.
# ---------------------------------------------------------------------------------------------
$dotnetTools = Join-Path $env:USERPROFILE ".dotnet\tools"
if (Test-Path $dotnetTools) { $env:PATH = "$env:PATH;$dotnetTools" }
$haveWix = (Get-Command wix -ErrorAction SilentlyContinue) -or (Get-Command candle -ErrorAction SilentlyContinue)
if (-not $haveWix) {
    Write-Host ""
    Write-Host "WiX Toolset not found -- skipping the installer (portable zip was still built)."
    return
}

Write-Host ""
Write-Host "Building German installer (jpackage --type exe)..."
$installerDir = Join-Path $distDir "installer"
New-Item -ItemType Directory -Path $installerDir | Out-Null
# jpackage picks its installer UI language from its own JVM locale: force German for the host setup.
& $jpackageExe `
    "-J-Duser.language=de" "-J-Duser.country=DE" `
    --type exe `
    --name "Desktop Doctor" `
    --app-version $version `
    --vendor "Desktop Doctor Contributors" `
    --description "Desktop Doctor - Windows-Diagnose und Fernwartung" `
    --icon (Join-Path $repoRoot "packaging\windows\app.ico") `
    --input $jpackageInput `
    --main-jar $mainJar `
    --main-class com.desktopdoctor.app.Launcher `
    --add-launcher "Desktop Doctor Techniker=$(Join-Path $repoRoot 'packaging\windows\technician-launcher-installer.properties')" `
    --win-menu `
    --win-menu-group "Desktop Doctor" `
    --win-shortcut `
    --win-dir-chooser `
    --win-upgrade-uuid "3308d613-c511-40d6-8c42-e48e912f74e9" `
    --dest $installerDir
if ($LASTEXITCODE -ne 0) { throw "jpackage (installer) failed." }

$setupName = "DesktopDoctor-$version-Setup.exe"
Move-Item (Join-Path $installerDir "Desktop Doctor-$version.exe") (Join-Path $distDir $setupName) -Force
Remove-Item $installerDir -Recurse -Force
Write-Host "Installer for the host computer: $(Join-Path $distDir $setupName)"
