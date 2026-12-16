# Start with the same course, activity state, screen brightness and device settings.
# Runs on the foreground app. Does not grade, import, uninstall or clear data.
param([ValidateSet('com.smrutra.app','com.smrutra.app.audit')][string]$Package='com.smrutra.app',
    [ValidateRange(5,300)][int]$Seconds=25,
    [ValidateSet('Idle','Scroll')][string]$Workload='Idle')
$ErrorActionPreference='Stop'
function Assert-Foreground {
    $focus = (adb shell dumpsys window | Select-String mCurrentFocus) -join ' '
    if (!$focus.Contains("$Package/")) {throw 'Expected app not in foreground'}
}
Assert-Foreground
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
if ((adb shell pidof -s $Package).Trim() -ne $appPid) {throw 'App restarted'}
[pscustomobject]@{
    sha256=$sha; workload=$Workload; seconds=$elapsed; cpuSeconds=$ticks/$hz
    cores=$ticks/$hz/$elapsed
    mainSeconds=($end.main-$start.main)/$hz
    renderSeconds=($end.render-$start.render)/$hz
    frames=@($gfx | Select-String 'Total frames rendered:|Janky frames:|^\d+th percentile:' | ForEach-Object Line)
    memoryKiB=@($memory | Select-String 'TOTAL PSS:|Graphics:|Native Heap:|Java Heap:' | ForEach-Object Line)
} | ConvertTo-Json
