<#
.SYNOPSIS
    Smrutra physical-device QA runner (PowerShell 5.1 compatible, zero external deps).
.DESCRIPTION
    Reuses User/Process ANDROID_HOME, ANDROID_SDK_ROOT, JAVA_HOME, and GRADLE_USER_HOME
    environment patterns to discover adb and aapt, inspect an authorized Android device,
    optionally verify and install an APK with `adb install -r` (preserving data), launch,
    capture UI hierarchy / screenshots / meminfo / gfxinfo / scoped logcat, and run opt-in
    accessibility/environment checks with guaranteed `finally` restoration.
    Saves all outputs outside Git by default. Never uninstalls or clears app data.
#>
[CmdletBinding()]
param(
    [string]$ApkPath = "",
    [string]$PackageId = "com.smrutra.app",
    [string]$Activity = "com.smrutra.app/.MainActivity",
    [string]$FixturePath = "",
    [string]$OutDir = "",
    [string]$Serial = "",
    [switch]$Install,
    [switch]$Launch,
    [switch]$CaptureUi,
    [switch]$Diagnostics,
    [switch]$StageFixture,
    [switch]$PreflightOnly,
    [switch]$DryRun,
    [switch]$TestFontScale200,
    [switch]$TestReducedMotion,
    [switch]$TestHighContrast,
    [switch]$TestAirplaneMode,
    [switch]$ConfirmAirplaneMode
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------
function Resolve-UserEnv {
    param([string[]]$Names)
    foreach ($name in $Names) {
        $cur = [Environment]::GetEnvironmentVariable($name, 'Process')
        if ([string]::IsNullOrWhiteSpace($cur)) {
            $userVal = [Environment]::GetEnvironmentVariable($name, 'User')
            if (-not [string]::IsNullOrWhiteSpace($userVal)) {
                [Environment]::SetEnvironmentVariable($name, $userVal, 'Process')
            }
        }
    }
}

function Find-SdkTool {
    param(
        [string]$ToolName,
        [string[]]$SubPaths
    )
    $roots = @()
    foreach ($envName in @('ANDROID_HOME', 'ANDROID_SDK_ROOT')) {
        $val = [Environment]::GetEnvironmentVariable($envName, 'Process')
        if (-not [string]::IsNullOrWhiteSpace($val) -and (Test-Path -LiteralPath $val)) {
            $roots += $val
        }
    }
    foreach ($fallback in @('F:\Android\Sdk', (Join-Path $env:LOCALAPPDATA 'Android\Sdk'))) {
        if (-not [string]::IsNullOrWhiteSpace($fallback) -and (Test-Path -LiteralPath $fallback)) {
            if ($roots -notcontains $fallback) { $roots += $fallback }
        }
    }

    foreach ($root in $roots) {
        foreach ($sub in $SubPaths) {
            if ($sub -eq 'build-tools-latest') {
                $btDir = Join-Path $root 'build-tools'
                if (Test-Path -LiteralPath $btDir) {
                    $candidates = Get-ChildItem -LiteralPath $btDir -Directory |
                        Sort-Object {
                            try { [version]$_.Name } catch { [version]'0.0.0' }
                        } -Descending
                    foreach ($c in $candidates) {
                        $cand = Join-Path $c.FullName $ToolName
                        if (Test-Path -LiteralPath $cand) { return $cand }
                    }
                }
            } else {
                $cand = Join-Path (Join-Path $root $sub) $ToolName
                if (Test-Path -LiteralPath $cand) { return $cand }
            }
        }
    }

    $cmd = Get-Command $ToolName -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    return $null
}

function Invoke-Adb {
    param(
        [string]$AdbExe,
        [string]$TargetSerial,
        [string[]]$AdbArgs,
        [switch]$AllowFailure
    )
    $fullArgs = @()
    if (-not [string]::IsNullOrWhiteSpace($TargetSerial)) {
        $fullArgs += @('-s', $TargetSerial)
    }
    $fullArgs += $AdbArgs
    # Windows PowerShell promotes successful adb transfer progress to errors.
    $prior = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $out = & $AdbExe @fullArgs 2>&1
    } finally { $ErrorActionPreference = $prior }
    $code = $LASTEXITCODE
    if (-not $AllowFailure -and $code -ne 0) {
        $joined = ($AdbArgs -join ' ')
        throw "adb $joined failed with exit code ${code}: $($out -join "`n")"
    }
    return [pscustomobject]@{
        ExitCode = $code
        Output   = ($out | ForEach-Object { $_.ToString() })
    }
}

$script:Checklist = New-Object System.Collections.Generic.List[object]
function Add-Check {
    param(
        [string]$Id,
        [string]$Gate,
        [ValidateSet('PASS', 'FAIL', 'NOT_RUN', 'MANUAL')]
        [string]$Status,
        [string]$Detail
    )
    $script:Checklist.Add([pscustomobject]@{
        id     = $Id
        gate   = $Gate
        status = $Status
        detail = $Detail
    })
}

# ---------------------------------------------------------------------------
# 1. Resolve environment & output directory (strictly outside Git)
# ---------------------------------------------------------------------------
Resolve-UserEnv -Names @('ANDROID_HOME', 'ANDROID_SDK_ROOT', 'JAVA_HOME', 'GRADLE_USER_HOME')

$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
if ([string]::IsNullOrWhiteSpace($OutDir)) {
    $baseLocal = if (-not [string]::IsNullOrWhiteSpace($env:LOCALAPPDATA)) {
        $env:LOCALAPPDATA
    } else {
        $env:TEMP
    }
    $OutDir = Join-Path (Join-Path (Join-Path $baseLocal 'Smrutra') 'device-qa') $timestamp
}
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$OutDir = (Resolve-Path -LiteralPath $OutDir).Path

$adbExe = Find-SdkTool -ToolName 'adb.exe' -SubPaths @('platform-tools')
$aaptExe = Find-SdkTool -ToolName 'aapt.exe' -SubPaths @('build-tools-latest')

if (-not $adbExe) {
    Add-Check -Id 'PRE-01' -Gate 'Host ADB binary discovery' -Status 'FAIL' -Detail 'adb.exe not found in ANDROID_HOME, ANDROID_SDK_ROOT, F:\Android\Sdk, or PATH.'
    throw 'adb.exe not found.'
}
$adbVer = (& $adbExe --version 2>&1 | Select-Object -First 2) -join ' | '
Add-Check -Id 'PRE-01' -Gate 'Host ADB binary discovery' -Status 'PASS' -Detail "$adbExe ($adbVer)"

if ($aaptExe) {
    Add-Check -Id 'PRE-02' -Gate 'Host AAPT binary discovery' -Status 'PASS' -Detail $aaptExe
} else {
    Add-Check -Id 'PRE-02' -Gate 'Host AAPT binary discovery' -Status 'NOT_RUN' -Detail 'aapt.exe not found; APK manifest inspection skipped if no APK.'
}

# ---------------------------------------------------------------------------
# 2. Discover authorized physical device (never log raw serial into report)
# ---------------------------------------------------------------------------
$devicesOut = & $adbExe devices -l 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "adb devices -l failed: $($devicesOut -join "`n")"
}
$authorized = @()
$otherStates = @()
foreach ($line in $devicesOut) {
    $text = $line.ToString().Trim()
    if ($text -match '^(\S+)\s+(device|unauthorized|offline)\b(.*)$') {
        $devId = $Matches[1]
        $state = $Matches[2]
        $meta = $Matches[3].Trim()
        if ($state -eq 'device') {
            $authorized += [pscustomobject]@{ Serial = $devId; Meta = $meta }
        } else {
            $otherStates += "$state ($meta)"
        }
    }
}

if ($authorized.Count -eq 0) {
    $detail = if ($otherStates.Count -gt 0) { "No authorized device. Found: $($otherStates -join '; ')" } else { 'No ADB devices attached.' }
    Add-Check -Id 'PRE-03' -Gate 'Authorized physical device' -Status 'FAIL' -Detail $detail
    throw $detail
}

$targetDevice = $null
if (-not [string]::IsNullOrWhiteSpace($Serial)) {
    $targetDevice = $authorized | Where-Object { $_.Serial -eq $Serial } | Select-Object -First 1
    if (-not $targetDevice) {
        throw 'Specified -Serial was not found among authorized ADB devices.'
    }
} elseif ($authorized.Count -gt 1) {
    throw "Multiple authorized ADB devices ($($authorized.Count)) attached. Re-run with -Serial."
} else {
    $targetDevice = $authorized[0]
}
$targetSerial = $targetDevice.Serial

# Query sanitized device properties
$manufacturer = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'getprop', 'ro.product.manufacturer')).Output -join '').Trim()
$model = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'getprop', 'ro.product.model')).Output -join '').Trim()
$androidRel = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'getprop', 'ro.build.version.release')).Output -join '').Trim()
$apiLevel = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'getprop', 'ro.build.version.sdk')).Output -join '').Trim()
$abiList = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'getprop', 'ro.product.cpu.abilist')).Output -join '').Trim()
$wmSize = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'wm', 'size')).Output -join ' ').Trim()
$wmDensity = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'wm', 'density')).Output -join ' ').Trim()

$deviceSummary = "$manufacturer $model | Android $androidRel (API $apiLevel) | ABIs: $abiList | $wmSize | $wmDensity"
Add-Check -Id 'PRE-03' -Gate 'Authorized physical device' -Status 'PASS' -Detail $deviceSummary

# Capability checks (Indic fonts, IMEs, TalkBack, uiautomator/screencap)
$fontsOut = (Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'ls', '/system/fonts') -AllowFailure).Output
$devanagariFonts = @($fontsOut | Where-Object { $_ -match 'Devanagari' })
$imeList = (Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'ime', 'list', '-s') -AllowFailure).Output
$talkbackPkg = (Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'pm', 'list', 'packages', 'com.google.android.marvin.talkback') -AllowFailure).Output
$bins = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'which', 'uiautomator', 'screencap', 'settings', 'wm', 'am', 'pm') -AllowFailure).Output -join ', ').Trim()

Add-Check -Id 'PRE-04' -Gate 'Device accessibility, fonts, and test tools' -Status 'PASS' -Detail "Devanagari fonts: $($devanagariFonts -join ', ') | TalkBack present: $([bool]($talkbackPkg -match 'talkback')) | IMEs: $($imeList -join ', ') | Bins: $bins"

# Record baseline settings BEFORE any opt-in mutations
$baseline = [ordered]@{
    font_scale                  = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'get', 'system', 'font_scale') -AllowFailure).Output -join '').Trim()
    animator_duration_scale     = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'get', 'global', 'animator_duration_scale') -AllowFailure).Output -join '').Trim()
    transition_animation_scale  = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'get', 'global', 'transition_animation_scale') -AllowFailure).Output -join '').Trim()
    window_animation_scale      = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'get', 'global', 'window_animation_scale') -AllowFailure).Output -join '').Trim()
    high_text_contrast_enabled  = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'get', 'secure', 'high_text_contrast_enabled') -AllowFailure).Output -join '').Trim()
    airplane_mode_on            = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'get', 'global', 'airplane_mode_on') -AllowFailure).Output -join '').Trim()
    ui_night_mode               = ((Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'get', 'secure', 'ui_night_mode') -AllowFailure).Output -join '').Trim()
}

# ---------------------------------------------------------------------------
# 3. APK inspection (SHA-256, package ID, ABI, no INTERNET permission)
# ---------------------------------------------------------------------------
$apkMeta = $null
if (-not [string]::IsNullOrWhiteSpace($ApkPath)) {
    if (-not (Test-Path -LiteralPath $ApkPath)) {
        Add-Check -Id 'APK-01' -Gate 'APK file exists & SHA-256' -Status 'FAIL' -Detail "APK not found at $ApkPath"
        throw "APK not found at $ApkPath"
    }
    $resolvedApk = (Resolve-Path -LiteralPath $ApkPath).Path
    $apkItem = Get-Item -LiteralPath $resolvedApk
    $apkHash = (Get-FileHash -Algorithm SHA256 -LiteralPath $resolvedApk).Hash
    $apkMeta = [ordered]@{
        path       = $resolvedApk
        size_bytes = $apkItem.Length
        sha256     = $apkHash
    }
    Add-Check -Id 'APK-01' -Gate 'APK file exists & SHA-256' -Status 'PASS' -Detail "$($apkItem.Name) ($($apkItem.Length) B, SHA-256: $apkHash)"

    if ($aaptExe) {
        $badging = & $aaptExe dump badging $resolvedApk 2>&1
        $badgingText = ($badging | ForEach-Object { $_.ToString() }) -join "`n"
        $perms = & $aaptExe dump permissions $resolvedApk 2>&1
        $permsText = ($perms | ForEach-Object { $_.ToString() }) -join "`n"
        $filesList = & $aaptExe list $resolvedApk 2>&1

        $pkgMatch = [regex]::Match($badgingText, "package:\s+name='([^']+)'")
        $actualPkg = if ($pkgMatch.Success) { $pkgMatch.Groups[1].Value } else { '<unknown>' }
        if ($actualPkg -ne $PackageId) {
            Add-Check -Id 'APK-02' -Gate 'APK package ID matches expected' -Status 'FAIL' -Detail "Expected $PackageId but APK declares $actualPkg"
            throw "APK package mismatch: expected $PackageId, got $actualPkg"
        }
        Add-Check -Id 'APK-02' -Gate 'APK package ID matches expected' -Status 'PASS' -Detail $actualPkg

        $hasInternet = $permsText -match 'android\.permission\.INTERNET'
        if ($hasInternet) {
            Add-Check -Id 'APK-03' -Gate 'Offline manifest (no INTERNET permission)' -Status 'FAIL' -Detail 'android.permission.INTERNET found in merged APK manifest!'
            throw 'APK contains INTERNET permission.'
        }
        Add-Check -Id 'APK-03' -Gate 'Offline manifest (no INTERNET permission)' -Status 'PASS' -Detail 'No android.permission.INTERNET present.'

        $hasSo = ($filesList -contains 'lib/arm64-v8a/libsmrutra_android.so')
        $hasDemo = ($filesList -contains 'assets/demo.smrpack')
        if ($hasSo -and $hasDemo) {
            Add-Check -Id 'APK-04' -Gate 'Native arm64 JNI & demo asset bundled' -Status 'PASS' -Detail 'lib/arm64-v8a/libsmrutra_android.so and assets/demo.smrpack present.'
        } else {
            Add-Check -Id 'APK-04' -Gate 'Native arm64 JNI & demo asset bundled' -Status 'FAIL' -Detail "hasSo=$hasSo, hasDemo=$hasDemo"
        }
    } else {
        Add-Check -Id 'APK-02' -Gate 'APK manifest & contents via AAPT' -Status 'NOT_RUN' -Detail 'aapt.exe not found.'
    }
} else {
    Add-Check -Id 'APK-01' -Gate 'APK verification' -Status 'NOT_RUN' -Detail 'No -ApkPath supplied (preflight/dry-run mode).'
}

# Check currently installed state (read-only)
$installedPkg = (Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'pm', 'list', 'packages', $PackageId) -AllowFailure).Output
$isInstalled = [bool]($installedPkg -match [regex]::Escape($PackageId))

# ---------------------------------------------------------------------------
# 4. Dry-run / Preflight exit boundary
# ---------------------------------------------------------------------------
$shouldMutateOrRunApp = (-not $PreflightOnly) -and (-not $DryRun)
$settingsModified = $false

try {
    if (-not $shouldMutateOrRunApp) {
        Add-Check -Id 'RUN-01' -Gate 'APK install (adb install -r, preserve data)' -Status 'NOT_RUN' -Detail 'Skipped because -PreflightOnly or -DryRun is active.'
        Add-Check -Id 'RUN-02' -Gate 'Launch & process health check' -Status 'NOT_RUN' -Detail 'Skipped because -PreflightOnly or -DryRun is active.'
    } else {
        # Optional fixture staging (push only; never deletes existing files/data)
        if ($StageFixture -and -not [string]::IsNullOrWhiteSpace($FixturePath)) {
            if (-not (Test-Path -LiteralPath $FixturePath)) {
                Add-Check -Id 'FIX-01' -Gate 'Stage .smrpack fixture to Download/' -Status 'FAIL' -Detail "Fixture not found: $FixturePath"
                throw "Fixture not found: $FixturePath"
            }
            $fxHash = (Get-FileHash -Algorithm SHA256 -LiteralPath $FixturePath).Hash
            $fxName = Split-Path -Leaf $FixturePath
            $remoteTarget = "/sdcard/Download/$fxName"
            Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('push', $FixturePath, $remoteTarget) | Out-Null
            Add-Check -Id 'FIX-01' -Gate 'Stage .smrpack fixture to Download/' -Status 'PASS' -Detail "Pushed $fxName (SHA-256: $fxHash) -> $remoteTarget"
        }

        # Opt-in install preserving data
        if ($Install) {
            if ([string]::IsNullOrWhiteSpace($ApkPath)) {
                Add-Check -Id 'RUN-01' -Gate 'APK install (adb install -r, preserve data)' -Status 'FAIL' -Detail '-Install requires -ApkPath.'
                throw '-Install requires -ApkPath.'
            }
            $instRes = Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('install', '-r', $ApkPath) -AllowFailure
            if ($instRes.ExitCode -ne 0) {
                Add-Check -Id 'RUN-01' -Gate 'APK install (adb install -r, preserve data)' -Status 'FAIL' -Detail ($instRes.Output -join ' ')
                throw "APK install failed: $($instRes.Output -join ' ')"
            }
            $isInstalled = $true
            Add-Check -Id 'RUN-01' -Gate 'APK install (adb install -r, preserve data)' -Status 'PASS' -Detail ($instRes.Output -join ' ')
        } else {
            Add-Check -Id 'RUN-01' -Gate 'APK install (adb install -r, preserve data)' -Status 'NOT_RUN' -Detail 'Pass -Install with -ApkPath to opt into adb install -r.'
        }

        # Opt-in accessibility / environment toggles (always restored in finally!)
        $restore = @{}
        if ($TestFontScale200) { $restore.font_scale = 'system' }
        if ($TestReducedMotion) {
            foreach ($k in @('animator_duration_scale','transition_animation_scale','window_animation_scale')) {
                $restore[$k] = 'global'
            }
        }
        if ($TestHighContrast) { $restore.high_text_contrast_enabled = 'secure' }
        if ($TestAirplaneMode -and $ConfirmAirplaneMode) { $restore.airplane_mode_on = 'global' }
        foreach ($k in $restore.Keys) {
            if ($baseline[$k] -notmatch '^(null|[0-9]+(\.[0-9]+)?)$' -or
                ($k -eq 'airplane_mode_on' -and $baseline[$k] -notin @('0','1'))) {
                throw "Unsafe baseline for $k. Skipping settings changes."
            }
        }
        $settingsModified = $restore.Count -gt 0
        if ($TestFontScale200) {
            Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'put', 'system', 'font_scale', '2.0') | Out-Null
            Add-Check -Id 'ENV-01' -Gate 'Opt-in 200% font scale active during run' -Status 'PASS' -Detail 'Set font_scale=2.0 (will restore in finally).'
        }
        if ($TestReducedMotion) {
            foreach ($k in @('animator_duration_scale', 'transition_animation_scale', 'window_animation_scale')) {
                Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'put', 'global', $k, '0') | Out-Null
            }
            Add-Check -Id 'ENV-02' -Gate 'Opt-in reduced motion active during run' -Status 'PASS' -Detail 'Set animation scales to 0 (will restore in finally).'
        }
        if ($TestHighContrast) {
            Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'settings', 'put', 'secure', 'high_text_contrast_enabled', '1') | Out-Null
            Add-Check -Id 'ENV-03' -Gate 'Opt-in high contrast text active during run' -Status 'PASS' -Detail 'Set high_text_contrast_enabled=1 (will restore in finally).'
        }
        if ($TestAirplaneMode) {
            if (-not $ConfirmAirplaneMode) {
                Add-Check -Id 'ENV-04' -Gate 'Opt-in airplane mode' -Status 'NOT_RUN' -Detail 'Skipped: pass -ConfirmAirplaneMode alongside -TestAirplaneMode to confirm consent.'
            } else {
                Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'cmd', 'connectivity', 'airplane-mode', 'enable') | Out-Null
                Add-Check -Id 'ENV-04' -Gate 'Opt-in airplane mode' -Status 'PASS' -Detail 'Enabled airplane mode (will restore in finally).'
            }
        }

        # Launch & process health
        if ($Launch) {
            if (-not $isInstalled) {
                Add-Check -Id 'RUN-02' -Gate 'Launch & process health check' -Status 'FAIL' -Detail "Package $PackageId is not installed on device."
                throw "Package $PackageId is not installed."
            }
            $startRes = Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'am', 'start', '-W', '-n', $Activity) -AllowFailure
            Start-Sleep -Seconds 2
            $pidRes = Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'pidof', $PackageId) -AllowFailure
            $appPid = ($pidRes.Output -join '').Trim()
            if ($startRes.ExitCode -ne 0 -or [string]::IsNullOrWhiteSpace($appPid)) {
                Add-Check -Id 'RUN-02' -Gate 'Launch & process health check' -Status 'FAIL' -Detail "Launch exit=$($startRes.ExitCode), pid='$appPid' | $($startRes.Output -join ' ')"
            } else {
                Add-Check -Id 'RUN-02' -Gate 'Launch & process health check' -Status 'PASS' -Detail "PID $appPid | $($startRes.Output -join ' ')"
            }

            if ($CaptureUi) {
                $shotPath = Join-Path $OutDir "screen-$timestamp.png"
                $cmdLine = "`"$adbExe`" -s $targetSerial exec-out screencap -p > `"$shotPath`""
                cmd /c $cmdLine | Out-Null
                $remoteXml = "/data/local/tmp/smrutra-$timestamp.xml"
                $localXml = Join-Path $OutDir "uidump-$timestamp.xml"
                Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'uiautomator', 'dump', $remoteXml) -AllowFailure | Out-Null
                Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('pull', $remoteXml, $localXml) -AllowFailure | Out-Null
                Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'rm', '-f', $remoteXml) -AllowFailure | Out-Null
                $shotSize = if (Test-Path -LiteralPath $shotPath) { (Get-Item -LiteralPath $shotPath).Length } else { 0 }
                $xmlExists = Test-Path -LiteralPath $localXml
                Add-Check -Id 'RUN-03' -Gate 'Sanitized UI screenshot & hierarchy capture' -Status $(if ($shotSize -gt 0 -and $xmlExists) { 'PASS' } else { 'FAIL' }) -Detail "Screenshot: $shotPath ($shotSize B); UI XML: $localXml (exists=$xmlExists)"
            }

            if ($Diagnostics -and -not [string]::IsNullOrWhiteSpace($appPid)) {
                $memOut = (Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'dumpsys', 'meminfo', $PackageId) -AllowFailure).Output
                $gfxOut = (Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell', 'dumpsys', 'gfxinfo', $PackageId) -AllowFailure).Output
                $logOut = (Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('logcat', '-d', '-v', 'time', "--pid=$appPid") -AllowFailure).Output
                $memOut | Set-Content -LiteralPath (Join-Path $OutDir 'meminfo.txt') -Encoding UTF8
                $gfxOut | Set-Content -LiteralPath (Join-Path $OutDir 'gfxinfo.txt') -Encoding UTF8
                $logOut | Set-Content -LiteralPath (Join-Path $OutDir 'logcat-pid.txt') -Encoding UTF8
                $pssLine = ($memOut | Select-String -Pattern 'TOTAL PSS:|TOTAL:' | Select-Object -First 2) -join ' | '
                $gfxLine = ($gfxOut | Select-String -Pattern 'Total frames rendered|Janky frames' | Select-Object -First 2) -join ' | '
                Add-Check -Id 'RUN-04' -Gate 'Targeted meminfo, gfxinfo & scoped logcat' -Status 'PASS' -Detail "$pssLine | $gfxLine (saved in $OutDir)"
            }
        } else {
            Add-Check -Id 'RUN-02' -Gate 'Launch & process health check' -Status 'NOT_RUN' -Detail 'Pass -Launch to start MainActivity and capture diagnostics.'
        }
    }
} finally {
    if ($settingsModified) {
        Write-Host 'Restoring original device settings...'
        $failed = @()
        foreach ($k in $restore.Keys) {
            $original = $baseline[$k]
            $command = if ($k -eq 'airplane_mode_on') {
                $mode = if ($original -eq '1') { 'enable' } else { 'disable' }
                @('shell','cmd','connectivity','airplane-mode',$mode)
            } elseif ($original -eq 'null') {
                @('shell','settings','delete',$restore[$k],$k)
            } else {
                @('shell','settings','put',$restore[$k],$k,$original)
            }
            try {
                Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs $command -AllowFailure | Out-Null
                $read = Invoke-Adb -AdbExe $adbExe -TargetSerial $targetSerial -AdbArgs @('shell','settings','get',$restore[$k],$k) -AllowFailure
                if ($read.ExitCode -ne 0 -or ($read.Output -join '').Trim() -ne $original) { $failed += $k }
            } catch { $failed += $k }
        }
        if ($failed.Count) { throw "Could not verify restored settings: $failed" }
        Add-Check -Id 'ENV-05' -Gate 'Settings restored' -Status 'PASS' -Detail ($restore.Keys -join ', ')
    }
}
# Add manual/device-only reminder entries so reports always stay honest about remaining gates
Add-Check -Id 'MAN-01' -Gate 'SAF pack import / duplicate import / backup export & restore' -Status 'MANUAL' -Detail 'Use tools/device-qa/ACCEPTANCE-CHECKLIST.md (no guessed coordinates).'
Add-Check -Id 'MAN-02' -Gate 'Physical keyboard/IME (Latin + Devanagari), TalkBack, force-stop resume' -Status 'MANUAL' -Detail 'Run interactive checks on device per ACCEPTANCE-CHECKLIST.md.'

# ---------------------------------------------------------------------------
# 5. Write sanitized JSON & Markdown report (outside Git)
# ---------------------------------------------------------------------------
$reportObj = [ordered]@{
    timestamp_utc  = (Get-Date).ToUniversalTime().ToString('o')
    package_id     = $PackageId
    installed      = $isInstalled
    preflight_only = [bool]$PreflightOnly
    dry_run        = [bool]$DryRun
    device         = [ordered]@{
        manufacturer = $manufacturer
        model        = $model
        android      = $androidRel
        api          = $apiLevel
        abis         = $abiList
        display_size = $wmSize
        density      = $wmDensity
        serial       = '[REDACTED]'
    }
    baseline       = $baseline
    apk            = $apkMeta
    checks         = $script:Checklist
}

$jsonPath = Join-Path $OutDir 'qa-report.json'
$mdPath = Join-Path $OutDir 'qa-report.md'
$reportObj | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $jsonPath -Encoding UTF8

$mdLines = New-Object System.Collections.Generic.List[string]
$mdLines.Add('# Smrutra Physical-Device QA Report')
$mdLines.Add('')
$mdLines.Add("- Timestamp (UTC): $($reportObj.timestamp_utc)")
$mdLines.Add("- Device (sanitized): $deviceSummary")
$mdLines.Add("- Package: ``$PackageId`` (installed=$isInstalled)")
if ($apkMeta) {
    $mdLines.Add("- APK: ``$($apkMeta.path)`` ($($apkMeta.size_bytes) B, SHA-256 ``$($apkMeta.sha256)``)")
} else {
    $mdLines.Add('- APK: none provided')
}
$mdLines.Add('')
$mdLines.Add('| ID | Gate | Status | Detail |')
$mdLines.Add('|---|---|---|---|')
foreach ($c in $script:Checklist) {
    $safeDetail = ($c.detail -replace '\|', '/' -replace "`r?`n", ' ')
    $mdLines.Add("| $($c.id) | $($c.gate) | $($c.status) | $safeDetail |")
}
$mdLines | Set-Content -LiteralPath $mdPath -Encoding UTF8

Write-Output "=== Smrutra Device QA Complete ==="
Write-Output "Device: $deviceSummary"
Write-Output "Package installed ($PackageId): $isInstalled"
Write-Output "Reports: $mdPath"
Write-Output "         $jsonPath"
$script:Checklist | Format-Table -AutoSize
