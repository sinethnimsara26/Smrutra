param([string]$ApkDirectory,[string]$OutputDirectory,[string[]]$Modes=@('glass','solid','solid','glass'))
$ErrorActionPreference='Stop'
$package='com.smrutra.app.audit'
$out=(New-Item -Force -Type Directory $OutputDirectory).FullName
function Assert-AuditForeground {
    if ((adb shell dumpsys window | Select-String mCurrentFocus) -notmatch 'com\.smrutra\.app\.audit/') {throw 'Audit lost focus'}
}
function Capture-Audit([string]$id) {
    Assert-AuditForeground
    adb shell screencap -p /data/local/tmp/smr-cost.png
    adb pull /data/local/tmp/smr-cost.png "$out/$id.png" 2>$null
    adb shell rm /data/local/tmp/smr-cost.png
}
function Measure-Screen([string]$id,[string]$gesture) {
    Capture-Audit $id
    adb shell dumpsys gfxinfo $package reset | Out-Null
    foreach($i in 1..3){
        Assert-AuditForeground
        adb shell $gesture
    }
    Start-Sleep -Milliseconds 500
    $stats=adb shell dumpsys gfxinfo $package | Select-String 'Total frames rendered:|Janky frames:|95th percentile:|95th gpu percentile:'
    $stats.Line | Set-Content "$out/$id.txt"
    "$id $($stats.Line -join ' ')"
    Capture-Audit "$id-end"
}
$index=0
foreach($mode in $Modes){
    $index++
    $apk=Join-Path $ApkDirectory "$mode.apk"
    $tool=Get-ChildItem "$env:ANDROID_HOME/build-tools/*/aapt.exe" | Sort-Object FullName -Descending | Select-Object -First 1
    if(!((& $tool.FullName dump badging $apk) -match "^package: name='com.smrutra.app.audit' ")) { throw 'Wrong APK' }
    adb install -r $apk
    if($LASTEXITCODE){throw 'Install failed'}
    adb shell am start -W -n "$package/com.smrutra.app.MainActivity" | Out-Null
    Start-Sleep 2
    Measure-Screen "$index-$mode-path" 'input swipe 480 370 480 1320 540; sleep 0.5; input swipe 480 1320 480 370 540; sleep 0.5'
    adb shell input tap 635 137
    Start-Sleep -Milliseconds 600
    adb shell input tap 345 530
    Start-Sleep 1
    Measure-Screen "$index-$mode-library" 'input swipe 355 1300 355 390 360; sleep 0.5; input swipe 355 390 355 1300 360; sleep 0.5'
    adb shell input keyevent 4
    Start-Sleep 1
}
