# Team14 Tetris - Portable Windows app generator.
# Run on Windows x64 with a JDK 21 (or use GitHub Actions).
# This script does not modify Java sources, build.gradle or macOS packaging.
[CmdletBinding()]
param([switch]$DebugConsole)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if ($env:OS -ne 'Windows_NT') {
    throw 'Run this script on Windows, or use the Windows GitHub Actions workflow.'
}

$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$AppName = 'Team14Tetris'
$GradleName = 'seoultech-se-tetris-team14'
$MainClass = 'seoultech.se.tetris.ui.MainMenuPreview'
$Gradlew = Join-Path $Root 'gradlew.bat'
$InputDir = Join-Path $Root "build\install\$GradleName\lib"
$MainJar = "$GradleName.jar"
$Icon = Join-Path $Root 'packaging\Team14Tetris.ico'
$ImageRoot = Join-Path $Root 'build\windows-app-image'
$ImageDir = Join-Path $ImageRoot $AppName
$DistRoot = Join-Path $Root 'build\dist'
$ZipFile = Join-Path $DistRoot 'Team14Tetris-Windows-x64.zip'

function Run-Checked {
    param([string]$Executable, [string[]]$CommandArgs, [string]$Label)
    Write-Host "[RUN] $Label" -ForegroundColor Cyan
    & $Executable @CommandArgs
    if ($LASTEXITCODE -ne 0) {
        throw "$Label failed with exit code $LASTEXITCODE"
    }
}

$Jpackage = $null
if ($env:JAVA_HOME) {
    $Candidate = Join-Path $env:JAVA_HOME 'bin\jpackage.exe'
    if (Test-Path -LiteralPath $Candidate -PathType Leaf) {
        $Jpackage = $Candidate
    }
}
if (-not $Jpackage) {
    $Found = Get-Command 'jpackage.exe' -ErrorAction SilentlyContinue
    if ($Found) { $Jpackage = $Found.Source }
}
if (-not $Jpackage) {
    throw 'JDK 21 jpackage.exe not found. Install a Windows x64 JDK 21.'
}
$JpackageVersion = ((& $Jpackage --version) | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $JpackageVersion -notmatch '^21(?:\.|$)') {
    throw "JDK 21 jpackage required. Found: $JpackageVersion"
}
if (-not (Test-Path -LiteralPath $Gradlew -PathType Leaf)) {
    throw "Missing Gradle wrapper: $Gradlew"
}
if (-not (Test-Path -LiteralPath $Icon -PathType Leaf)) {
    throw "Missing Windows icon: $Icon"
}

Push-Location $Root
try {
    Write-Host '[1/4] Compile application with Windows JavaFX dependencies' -ForegroundColor Green
    Run-Checked $Gradlew @('--no-daemon','installDist') 'Gradle installDist'

    $MainJarPath = Join-Path $InputDir $MainJar
    if (-not (Test-Path -LiteralPath $MainJarPath -PathType Leaf)) {
        throw "Missing application JAR: $MainJarPath"
    }
    $NativeGraphics = @(Get-ChildItem -LiteralPath $InputDir -Filter 'javafx-graphics-*-win.jar' -File -ErrorAction SilentlyContinue)
    if ($NativeGraphics.Count -eq 0) {
        throw 'Windows JavaFX graphics JAR not found. Do not reuse macOS build output.'
    }

    Write-Host '[2/4] Build Windows .exe + bundled Java runtime' -ForegroundColor Green
    New-Item -ItemType Directory -Path $ImageRoot,$DistRoot -Force | Out-Null
    if (Test-Path -LiteralPath $ImageDir) {
        Remove-Item -LiteralPath $ImageDir -Recurse -Force
    }
    $PackageArgs = @(
        '--type', 'app-image',
        '--name', $AppName,
        '--app-version', '1.0',
        '--dest', $ImageRoot,
        '--input', $InputDir,
        '--main-jar', $MainJar,
        '--main-class', $MainClass,
        '--icon', $Icon
    )
    if ($DebugConsole) { $PackageArgs += '--win-console' }
    Run-Checked $Jpackage $PackageArgs 'jpackage Windows app-image'

    $Exe = Join-Path $ImageDir "$AppName.exe"
    $Runtime = Join-Path $ImageDir 'runtime'
    if (-not (Test-Path -LiteralPath $Exe -PathType Leaf)) {
        throw "Windows executable is missing: $Exe"
    }
    if (-not (Test-Path -LiteralPath $Runtime -PathType Container)) {
        throw "Bundled Java runtime is missing: $Runtime"
    }

    Write-Host '[3/4] Include simple instructions and ZIP the full app folder' -ForegroundColor Green
    @'
TEAM14 TETRIS - WINDOWS

1. Keep this folder and its contents together.
2. Double-click Team14Tetris.exe to launch the game.
3. You do NOT need to install Java or Gradle.
4. If Windows asks about network access, allow it on a private network to play P2P.

Please do not move Team14Tetris.exe away from its app/ and runtime/ folders.
This unsigned class-project app may show a Windows SmartScreen warning.
'@ | Set-Content -LiteralPath (Join-Path $ImageDir 'README-Windows.txt') -Encoding UTF8

    if (Test-Path -LiteralPath $ZipFile -PathType Leaf) {
        Remove-Item -LiteralPath $ZipFile -Force
    }
    # Zip includes Team14Tetris/ as its top-level folder.
    Compress-Archive -LiteralPath $ImageDir -DestinationPath $ZipFile -CompressionLevel Optimal
    if (-not (Test-Path -LiteralPath $ZipFile -PathType Leaf)) {
        throw 'Portable ZIP was not created.'
    }

    Write-Host '[4/4] Done' -ForegroundColor Green
    Write-Host "ZIP to share: $ZipFile"
    Write-Host "Double-click launcher: $Exe"
    Write-Host 'Unzip -> Team14Tetris -> Team14Tetris.exe (no Java installation required).'
} finally {
    Pop-Location
}
