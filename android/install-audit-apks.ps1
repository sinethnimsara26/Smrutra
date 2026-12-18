param(
    [Parameter(Mandatory)] [string] $Sdk,
    [Parameter(Mandatory)] [string] $AppApk,
    [Parameter(Mandatory)] [string] $TestApk,
    [switch] $VerifyOnly
)

$ErrorActionPreference = 'Stop'
$sdkRoot = (Resolve-Path -LiteralPath $Sdk).Path
$adb = Join-Path $sdkRoot 'platform-tools/adb.exe'
$aapt = Get-ChildItem -LiteralPath (Join-Path $sdkRoot 'build-tools') -Directory |
    Sort-Object { [version]$_.Name } -Descending |
    ForEach-Object { Join-Path $_.FullName 'aapt.exe' } |
    Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
if (!$aapt) { throw 'Android SDK aapt.exe is required.' }

$app = (Resolve-Path -LiteralPath $AppApk).Path
$test = (Resolve-Path -LiteralPath $TestApk).Path
function Assert-AuditApk([string] $Path, [string] $Package) {
    $metadata = & $aapt dump badging $Path
    if ($LASTEXITCODE -ne 0) { throw "Could not read APK metadata from $Path." }
    $pattern = "^package: name='" + [regex]::Escape($Package) + "' "
    if (-not ($metadata -match $pattern)) { throw "Expected package $Package in $Path." }
}
Assert-AuditApk $app 'com.smrutra.app.audit'
Assert-AuditApk $test 'com.smrutra.app.audit.test'
if ($VerifyOnly) { return }
& $adb install -r $app
if ($LASTEXITCODE -ne 0) { throw 'Audit app installation failed.' }
& $adb install -r -t $test
if ($LASTEXITCODE -ne 0) { throw 'Audit test installation failed.' }
