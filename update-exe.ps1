<#
.SYNOPSIS
    Met a jour l'application desktop Orangia.exe avec la derniere version du code.
.DESCRIPTION
    1. Compile le projet et genere le JAR via Maven (`mvn clean package -DskipTests`).
    2. Copie les dependances runtime et le nouveau `orangia-1.0-SNAPSHOT.jar`.
    3. Met a jour `AppData\Local\Orangia\Orangia` (mise a jour rapide du dossier `app`,
       ou reconstruction complete via `jpackage` avec `-Full` ou si `Orangia.exe` est absent).
#>
param(
    [switch]$Full
)

$ErrorActionPreference = "Stop"

$ProjectDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$InstallParent = Join-Path $env:LOCALAPPDATA "Orangia"
$AppImageDir = Join-Path $InstallParent "Orangia"
$AppDir = Join-Path $AppImageDir "app"
$ExePath = Join-Path $AppImageDir "Orangia.exe"
$InputDir = Join-Path $ProjectDir "target\jpackage-input"
$IconPath = Join-Path $ProjectDir "src\main\resources\com\orangia\images\icons\orangia.ico"

# 1. Verifier que Orangia.exe n'est pas en cours d'execution
$running = Get-Process -Name "Orangia" -ErrorAction SilentlyContinue
if ($running) {
    Write-Error "Veuillez fermer Orangia.exe avant de lancer la mise a jour."
    exit 1
}

Push-Location $ProjectDir
try {
    Write-Host "[1/3] Compilation et creation du JAR (mvn clean package -DskipTests)..." -ForegroundColor Cyan
    & mvn clean package -DskipTests
    if ($LASTEXITCODE -ne 0) { throw "Echec de mvn package." }

    Write-Host "[2/3] Preparation des JARs et dependances..." -ForegroundColor Cyan
    if (Test-Path $InputDir) {
        Remove-Item -Recurse -Force $InputDir
    }
    New-Item -ItemType Directory -Path $InputDir | Out-Null

    & mvn dependency:copy-dependencies -DincludeScope=runtime "-DoutputDirectory=$InputDir"
    if ($LASTEXITCODE -ne 0) { throw "Echec de dependency:copy-dependencies." }

    $BuiltJar = Join-Path $ProjectDir "target\orangia-1.0-SNAPSHOT.jar"
    if (-not (Test-Path $BuiltJar)) { throw "JAR introuvable : $BuiltJar" }
    Copy-Item -Force $BuiltJar (Join-Path $InputDir "orangia-1.0-SNAPSHOT.jar")

    if ($Full -or -not (Test-Path $ExePath)) {
        Write-Host "[3/3] Reconstruction complete de Orangia.exe via jpackage..." -ForegroundColor Cyan
        if (Test-Path $AppImageDir) {
            Remove-Item -Recurse -Force $AppImageDir
        }
        if (-not (Test-Path $InstallParent)) {
            New-Item -ItemType Directory -Path $InstallParent | Out-Null
        }
        $jpackageArgs = @(
            "--type", "app-image",
            "--name", "Orangia",
            "--app-version", "1.0.0",
            "--input", $InputDir,
            "--main-jar", "orangia-1.0-SNAPSHOT.jar",
            "--main-class", "com.orangia.Launcher",
            "--dest", $InstallParent,
            "--java-options", "--enable-native-access=ALL-UNNAMED"
        )
        if (Test-Path $IconPath) {
            $jpackageArgs += @("--icon", $IconPath)
        }
        & jpackage @jpackageArgs
        if ($LASTEXITCODE -ne 0) { throw "Echec de jpackage." }
    } else {
        Write-Host "[3/3] Mise a jour de $AppDir..." -ForegroundColor Cyan
        # Supprimer les anciens JARs dans app/ tout en conservant Orangia.cfg et .jpackage.xml
        Get-ChildItem -Path $AppDir -Filter "*.jar" | Remove-Item -Force
        Copy-Item -Force (Join-Path $InputDir "*.jar") $AppDir

        # Regenerer Orangia.cfg avec la liste exacte des JARs
        $cfgLines = [System.Collections.Generic.List[string]]::new()
        $cfgLines.Add("[Application]")
        $cfgLines.Add("app.classpath=`$APPDIR\orangia-1.0-SNAPSHOT.jar")
        $cfgLines.Add("app.mainclass=com.orangia.Launcher")
        Get-ChildItem -Path $AppDir -Filter "*.jar" |
            Where-Object { $_.Name -ne "orangia-1.0-SNAPSHOT.jar" } |
            Sort-Object Name |
            ForEach-Object { $cfgLines.Add("app.classpath=`$APPDIR\$($_.Name)") }
        $cfgLines.Add("")
        $cfgLines.Add("[JavaOptions]")
        $cfgLines.Add("java-options=-Djpackage.app-version=1.0.0")
        $cfgLines.Add("java-options=--enable-native-access=ALL-UNNAMED")
        $cfgPath = Join-Path $AppDir "Orangia.cfg"
        [System.IO.File]::WriteAllLines($cfgPath, $cfgLines, [System.Text.UTF8Encoding]::new($false))
    }

    Write-Host ""
    Write-Host "Mise a jour terminee avec succes : $ExePath" -ForegroundColor Green
} finally {
    Pop-Location
}
