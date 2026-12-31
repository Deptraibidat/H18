<#
.SYNOPSIS
  Packages GameLauncher + PCRuntime APKs, verifies matching signatures,
  computes size + SHA-256, generates update.json, and optionally publishes
  a GitHub Release (dry-run by default).
  NEVER uploads keys/, keystore passwords, games, saves, or logs.
#>
param(
    [string]$Version = "1.0.0",
    [string]$Repo = "Deptraibidat/H18",
    [string]$Notes = "Release v$Version",
    [switch]$SkipBuild,
    [switch]$Publish
)

$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'C:\Users\Hieu\tools\jdk-17'
$env:ANDROID_HOME = 'C:\Users\Hieu\tools\android-sdk'
$env:ANDROID_SDK_ROOT = 'C:\Users\Hieu\tools\android-sdk'
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\build-tools\35.0.0;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:PATH"

if (-not $SkipBuild) {
    Push-Location 'D:\WineAndroid\pc-runtime'
    .\gradlew.bat testReleaseUnitTest assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { Pop-Location; throw "PCRuntime build failed" }
    Pop-Location

    Push-Location 'D:\WineAndroid\launcher'
    .\gradlew.bat testReleaseUnitTest assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { Pop-Location; throw "GameLauncher build failed" }
    Pop-Location
}

$pcSrc = 'D:\WineAndroid\pc-runtime\app\build\outputs\apk\release\app-release.apk'
$glSrc = 'D:\WineAndroid\launcher\app\build\outputs\apk\release\app-release.apk'
if (-not (Test-Path $pcSrc)) { throw "Missing $pcSrc" }
if (-not (Test-Path $glSrc)) { throw "Missing $glSrc" }

$relDir = 'D:\WineAndroid\dist\release'
New-Item -ItemType Directory -Force -Path $relDir | Out-Null
$pcDst = Join-Path $relDir "PCRuntime-$Version.apk"
$glDst = Join-Path $relDir "GameLauncher-$Version.apk"
Copy-Item -Force $pcSrc $pcDst
Copy-Item -Force $glSrc $glDst

# Verify matching signatures
$pcCert = (apksigner.bat verify --print-certs $pcDst | Select-String 'certificate SHA-256 digest').Line
$glCert = (apksigner.bat verify --print-certs $glDst | Select-String 'certificate SHA-256 digest').Line
if (-not $pcCert -or ($pcCert -ne $glCert)) {
    throw "Signing certificate mismatch! PCRuntime=[$pcCert] GameLauncher=[$glCert]"
}

function Get-ApkVersionCode([string]$apkPath) {
    $line = (aapt2.exe dump badging $apkPath | Select-String '^package:').Line
    if ($line -match "versionCode='(\d+)'") { return [int64]$Matches[1] }
    throw "Cannot parse versionCode from $apkPath"
}

$pcCode = Get-ApkVersionCode $pcDst
$glCode = Get-ApkVersionCode $glDst
$pcSize = (Get-Item $pcDst).Length
$glSize = (Get-Item $glDst).Length
$pcHash = (Get-FileHash -Algorithm SHA256 -Path $pcDst).Hash.ToLowerInvariant()
$glHash = (Get-FileHash -Algorithm SHA256 -Path $glDst).Hash.ToLowerInvariant()

$manifest = [ordered]@{
    pcruntime = [ordered]@{
        versionCode = $pcCode
        versionName = $Version
        url         = "https://github.com/$Repo/releases/download/v$Version/PCRuntime-$Version.apk"
        size        = $pcSize
        sha256      = $pcHash
        notes       = $Notes
    }
    launcher  = [ordered]@{
        versionCode = $glCode
        versionName = $Version
        url         = "https://github.com/$Repo/releases/download/v$Version/GameLauncher-$Version.apk"
        size        = $glSize
        sha256      = $glHash
        notes       = $Notes
    }
}

$jsonPath = Join-Path $relDir 'update.json'
$jsonText = ($manifest | ConvertTo-Json -Depth 5) + "`n"
# Write UTF-8 WITHOUT BOM (PowerShell 5.1 Set-Content -Encoding UTF8 adds EF BB BF which breaks strict JSON parsers)
[System.IO.File]::WriteAllText($jsonPath, $jsonText, (New-Object System.Text.UTF8Encoding($false)))

Write-Host "=== Release package prepared in $relDir ==="
Write-Host "PCRuntime-$Version.apk    : code=$pcCode size=$pcSize sha256=$pcHash"
Write-Host "GameLauncher-$Version.apk : code=$glCode size=$glSize sha256=$glHash"
Write-Host "update.json               : $jsonPath"
Write-Host "Signature check           : MATCH"

if ($Publish) {
    $gh = 'C:\Users\Hieu\.gemini\config\plugins\github\skills\github\scripts\gh.cmd'
    Write-Host "Publishing GitHub Release v$Version to $Repo..."
    & $gh release create "v$Version" $pcDst $glDst $jsonPath -R $Repo --title "v$Version" --notes $Notes
    if ($LASTEXITCODE -ne 0) { throw "gh release create failed" }
} else {
    Write-Host "Dry-run mode complete. Re-run with -Publish only after confirming public repo $Repo exists."
}
