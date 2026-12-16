# Start with the same course, activity state, screen brightness and device settings.
# Runs on the foreground app. DemoLesson grades only the isolated audit fixture.
param([ValidateSet('com.smrutra.app','com.smrutra.app.audit')][string]$Package='com.smrutra.app',
    [ValidateRange(5,300)][int]$Seconds=25,
    [ValidateSet('Idle','Scroll','DemoLesson')][string]$Workload='Idle')
$ErrorActionPreference='Stop'
function Assert-Foreground {
    $focus = (adb shell dumpsys window | Select-String mCurrentFocus) -join ' '
    if (!$focus.Contains("$Package/")) {throw 'Expected app not in foreground'}
}
function Assert-DemoScreen([string[]]$labels) {
    if ($Package -ne 'com.smrutra.app.audit') {throw 'DemoLesson requires the isolated audit package'}
    Assert-Foreground
    if ((adb shell wm size) -notcontains 'Physical size: 720x1610') {throw 'Unexpected screen size'}
    $file = '/data/local/tmp/smrutra-bench-' + [guid]::NewGuid().ToString('N') + '.xml'
    try {
        adb shell uiautomator dump $file | Out-Null
        [xml]$tree = adb shell cat $file
        $nodes = $tree.SelectNodes('//node') | Where-Object { $_.package -eq $Package }
        foreach ($label in $labels) {
            if ($label -notin $nodes.text -and $label -notin $nodes.'content-desc') {
                throw "Invalid demo screen, expected $label"
            }
        }
    } finally { adb shell rm -f $file | Out-Null }
}
Assert-Foreground
if ($Workload -eq 'DemoLesson') { Assert-DemoScreen @('Compass','An instrument that indicates direction.') }
$appPid = (adb shell pidof -s $Package).Trim()
if ($appPid -notmatch '^\d+$') {throw 'Missing process'}
$hz = [int](adb shell getconf CLK_TCK)
function Get-StatTicks([string]$line) {
    if ($line -notmatch '^\d+ \(.*\) (.*)$') {throw 'Process counters unavailable'}
    $fields = $Matches[1].Split(' ')
    [long]$fields[11] + [long]$fields[12]
}
# Identify the renderer once outside the timed interval. A single adb read
# samples all counters without including a thread-list scan in the result.
$task="/proc/$appPid/task"
$render = @(adb shell "cat $task/*/stat" | Where-Object {$_ -match '^\d+ \(RenderThread\) '})
if ($render.Count -ne 1) {throw 'Expected a single active RenderThread'}
$renderId=$render[0].Split(' ')[0]
function Get-ProcessTicks {
    $rows = @(adb shell "cat /proc/$appPid/stat $task/$appPid/stat $task/$renderId/stat")
    if ($rows.Count -ne 3 -or $rows[2] -notmatch '^\d+ \(RenderThread\) ') {throw 'Lost thread counters'}
    [pscustomobject]@{
        total=Get-StatTicks $rows[0]
        main=Get-StatTicks $rows[1]
        render=Get-StatTicks $rows[2]
    }
}
$path=(adb shell pm path $Package | Select-Object -First 1).Trim().Substring(8)
$sha=(adb shell sha256sum $path).Split(' ')[0]
adb shell dumpsys gfxinfo $Package reset | Out-Null
$start=Get-ProcessTicks
$timer=[Diagnostics.Stopwatch]::StartNew()
if ($Workload -eq 'Idle') { Start-Sleep -Seconds $Seconds }
elseif ($Workload -eq 'DemoLesson') {
    # Wait for each complete cheer, including the settling frames.
    foreach ($y in 822,1156,1188,1156) {
        Assert-Foreground
        adb shell "input tap 360 $y; sleep .5; input tap 360 1495; sleep 3.2"
        Assert-Foreground
        adb shell "input tap 360 1495; sleep 1.8"
    }
    Start-Sleep -Seconds 4
}
else {
    # HONOR 720x1610, Home. Use the same number of gestures for each build.
    foreach ($i in 1..4) {
        Assert-Foreground
        adb shell "input swipe 460 1230 460 570 450; sleep .7; input swipe 460 570 460 1230 450; sleep .7"
    }
}
$end=Get-ProcessTicks
$elapsed=$timer.Elapsed.TotalSeconds
$ticks=$end.total-$start.total
$gfx=adb shell dumpsys gfxinfo $Package
$memory=adb shell dumpsys meminfo $Package
Assert-Foreground
if ($Workload -eq 'DemoLesson') { Assert-DemoScreen @('Correct 4/4','Accuracy 100%') }
if ((adb shell pidof -s $Package).Trim() -ne $appPid) {throw 'App restarted'}
[pscustomobject]@{
    sha256=$sha; workload=$Workload; seconds=$elapsed; cpuSeconds=$ticks/$hz
    cores=$ticks/$hz/$elapsed
    mainSeconds=($end.main-$start.main)/$hz
    renderSeconds=($end.render-$start.render)/$hz
    frames=@($gfx | Select-String 'Total frames rendered:|Janky frames:|^\d+th percentile:' | ForEach-Object Line)
    memoryKiB=@($memory | Select-String 'TOTAL PSS:|Graphics:|Native Heap:|Java Heap:' | ForEach-Object Line)
} | ConvertTo-Json
