param(
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
Push-Location $root
try {
    if (-not $SkipBuild) {
        & .\gradlew.bat :app:assembleRelease --console=plain
        if ($LASTEXITCODE -ne 0) {
            throw "La build release a échoué (code $LASTEXITCODE)."
        }
    }

    $gradle = Get-Content 'app\build.gradle.kts' -Raw
    if ($gradle -notmatch 'versionCode = versionCodeOverride \?: (\d+)') {
        throw "versionCode introuvable dans app/build.gradle.kts"
    }
    $versionCode = $Matches[1]
    if ($gradle -notmatch 'versionName = versionNameOverride \?: "([^"]+)"') {
        throw "versionName introuvable dans app/build.gradle.kts"
    }
    $versionName = $Matches[1]

    $source = 'app\build\outputs\apk\release\app-release.apk'
    if (-not (Test-Path $source)) {
        throw "APK release introuvable : $source"
    }

    $versioned = "Bazary-$versionName.apk"
    Copy-Item $source $versioned -Force
    Copy-Item $source 'Bazary-latest.apk' -Force

    $hash = (Get-FileHash $versioned -Algorithm SHA256).Hash
    Write-Host ""
    Write-Host "APK release : $versionName (versionCode $versionCode)"
    Write-Host "  $versioned"
    Write-Host "  Bazary-latest.apk"
    Write-Host "  SHA-256 : $hash"
} finally {
    Pop-Location
}
