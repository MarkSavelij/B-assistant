# measure.ps1 - B-assistant Lens launch latency measurement.
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File .\measure.ps1 [runs]
#
# Triggers B-assistant via its launcher icon (LaunchActivity -> VoiceInteractionService.showSession)
# and measures from LaunchActivity start to LensActivity Displayed in system logcat.
#
# NOTE: output is intentionally ASCII-only for PowerShell 5.1 compatibility.

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$localAdb = Join-Path $root 'cache\android-sdk\platform-tools\adb.exe'
if (Test-Path $localAdb) {
    $adb = $localAdb
} elseif ($env:ANDROID_HOME -and (Test-Path (Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'))) {
    $adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
} else {
    $adb = 'adb'
}

$pkg = 'com.bassistant.app'
$runs = if ($args.Count -ge 1) { [int]$args[0] } else { 5 }

function Get-Stamp {
    param([string]$Line)
    if ($Line -match '^\s*(\d{2})-(\d{2})\s+(\d{2}):(\d{2}):(\d{2})\.(\d{3})') {
        return [datetime]::new((Get-Date).Year, [int]$Matches[1], [int]$Matches[2],
            [int]$Matches[3], [int]$Matches[4], [int]$Matches[5], [int]$Matches[6])
    }
    return $null
}

function Get-Delta {
    param($From, $To)
    if ($null -eq $From -or $null -eq $To) { return -1 }
    return [math]::Round(($To - $From).TotalMilliseconds)
}

$online = & $adb devices | Select-Object -Skip 1 | Where-Object { $_.Trim() }
if (-not $online) {
    Write-Host 'No device. Enable USB debugging.' -ForegroundColor Red
    exit 1
}

Write-Host "Runs: $runs. Each run: press Home, then launch B-assistant once." -ForegroundColor Yellow
$results = @()

for ($i = 1; $i -le $runs; $i++) {
    & $adb shell 'input keyevent KEYCODE_HOME' 2>&1 | Out-Null
    Start-Sleep -Milliseconds 1500
    & $adb logcat -c 2>&1 | Out-Null

    & $adb shell "am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $pkg/.LaunchActivity" 2>&1 | Out-Null
    Start-Sleep -Seconds 2

    $raw = & $adb logcat -d -v time 2>&1 | Out-String
    $t0 = $null
    $tDisplayed = $null
    $pub = ''
    $problems = @()

    foreach ($line in ($raw -split "`r?`n")) {
        if ($null -eq $t0 -and $line -match "ActivityTaskManager.*START u0.*$pkg/\.LaunchActivity") {
            $t0 = Get-Stamp $line
        }
        elseif ($line -match 'ActivityTaskManager.*Displayed.*LensActivity') {
            $tDisplayed = Get-Stamp $line
        }
        elseif ($line -match 'LensLauncher.*(Published .*)$') {
            $pub = $Matches[1].Trim()
        }
        elseif ($line -match 'bassistant.*(Timed out waiting for|Failed to encode|FATAL EXCEPTION)|System returned null screenshot') {
            $problems += $line.Trim()
        }
    }

    $total = Get-Delta $t0 $tDisplayed

    if ($total -lt 0) {
        Write-Host ("run {0}: NOT RECOGNISED - B-assistant not default assistant, or Lens never opened" -f $i) -ForegroundColor Red
        $raw -split "`r?`n" |
            Where-Object { $_ -match 'AssistantInteractionService|AssistantSession|LensLauncher|CaptureFileProvider|SetupNavigator' } |
            Select-Object -Last 10 |
            ForEach-Object { Write-Host "    $_" }
    }
    else {
        $results += $total
        $note = if ($pub) { "  [$pub]" } else { '' }
        $color = 'Green'
        if ($problems.Count -gt 0) {
            $note += '  PROBLEM: ' + ($problems -join '; ')
            $color = 'Yellow'
        }
        Write-Host ("run {0}: {1,4} ms{2}" -f $i, $total, $note) -ForegroundColor $color
    }
}

if ($results.Count -gt 0) {
    $sorted = @($results | Sort-Object)
    $median = $sorted[[int](($sorted.Count - 1) / 2)]
    Write-Host ''
    Write-Host ("MIN {0} ms   MEDIAN {1} ms   MAX {2} ms   (good runs: {3})" -f $sorted[0], $median, $sorted[-1], $results.Count) -ForegroundColor Cyan
}
else {
    Write-Host 'No run was recognised.' -ForegroundColor Red
    exit 1
}
