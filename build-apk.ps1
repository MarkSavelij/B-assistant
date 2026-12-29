# build-apk.ps1 - build B-assistant APK
# Usage:  powershell -ExecutionPolicy Bypass -File .\build-apk.ps1 [assembleRelease]
# Uses a local toolchain in .\cache if present, otherwise falls back to system JAVA_HOME / ANDROID_HOME.

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

$localJdkDir = Join-Path $root 'cache\jdk'
if (Test-Path $localJdkDir) {
    $jdk = Get-ChildItem $localJdkDir -Directory | Select-Object -First 1
    if ($jdk) {
        $env:JAVA_HOME = $jdk.FullName
    }
}

$localSdk = Join-Path $root 'cache\android-sdk'
if (Test-Path $localSdk) {
    $env:ANDROID_HOME     = $localSdk
    $env:ANDROID_SDK_ROOT = $localSdk
}

$localGradle = Join-Path $root 'cache\gradle-home'
if (Test-Path $localGradle) {
    $env:GRADLE_USER_HOME = $localGradle
    $env:ANDROID_USER_HOME = Join-Path $root 'cache\.android'
}

$extraPaths = @()
if ($env:JAVA_HOME)    { $extraPaths += (Join-Path $env:JAVA_HOME 'bin') }
if ($env:ANDROID_HOME) { $extraPaths += (Join-Path $env:ANDROID_HOME 'platform-tools') }
if ($extraPaths.Count -gt 0) {
    $env:PATH = ($extraPaths -join ';') + ';' + $env:PATH
}

Set-Location $root
Write-Host "JAVA_HOME = $env:JAVA_HOME"
Write-Host "SDK       = $env:ANDROID_HOME"
Write-Host "Gradle    = $env:GRADLE_USER_HOME"
Write-Host ""

if (-not $args -or $args.Count -eq 0) { $args = @('assembleRelease') }

& .\gradlew.bat @args
$code = $LASTEXITCODE

Write-Host ""
if ($code -eq 0) {
    $distDir = Join-Path $root 'dist'
    if (-not (Test-Path $distDir)) {
        New-Item -ItemType Directory -Path $distDir | Out-Null
    }
    Get-ChildItem "$root\app\build\outputs\apk" -Recurse -Filter *.apk | ForEach-Object {
        Write-Host ("APK: {0}  ({1:N1} KB)" -f $_.FullName, ($_.Length / 1KB)) -ForegroundColor Green
        if ($_.Name -like '*-release.apk') {
            $dst = Join-Path $distDir 'B-assistant.apk'
            Copy-Item -Force $_.FullName $dst
            Write-Host ("Dist: {0}" -f $dst) -ForegroundColor Cyan
        }
    }
} else {
    Write-Host "BUILD FAILED (exit $code)" -ForegroundColor Red
}
exit $code
