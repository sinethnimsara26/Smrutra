param(
    [Parameter(Mandatory)][string]$Manifest,
    [Parameter(Mandatory)][string]$AssetRoot
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
& (Join-Path $PSScriptRoot 'Test-CastAssets.ps1') -Manifest $Manifest -AssetRoot $AssetRoot
$data = Get-Content -LiteralPath $Manifest -Raw | ConvertFrom-Json
$map = Get-Content -LiteralPath (Join-Path $repo 'assets/cast/lead-map.json') -Raw | ConvertFrom-Json
$entries = @($data.assets | Where-Object {
    $_.stage -eq 'approved' -and $_.variant -eq 'full_pose' -and
        $_.path.EndsWith('.webp') -and $_.qa -eq 'ready'
})
if (!$entries.Count) { throw 'No reviewed WebP poses to stage.' }
$dest = Join-Path $repo 'android/app/build/localCastAssets'
if (Test-Path -LiteralPath $dest) {
    throw "Move aside the previous staging directory before staging: $dest"
}
$seen = @{}
foreach ($entry in $entries) {
    $guide = $map.($entry.character).guide
    $key = "$guide/$($entry.expression)"
    if ($seen.ContainsKey($key)) { throw "Choose a single outfit for $key." }
    $seen[$key] = $entry
    if ($entry.width -gt 640 -or $entry.height -gt 640) { throw "Oversized pose: $key" }
    $source = Join-Path $AssetRoot $entry.path
    $alpha = & ffmpeg -v error -i $source -vf 'format=rgba,alphaextract' -frames:v 1 -f framemd5 -
    if ($LASTEXITCODE -or !$alpha) { throw "Unable to decode alpha: $key" }
    $stats = & ffmpeg -hide_banner -i $source -vf 'format=rgba,alphaextract,signalstats,metadata=print:file=-' -frames:v 1 -f null NUL 2>$null
    if ($LASTEXITCODE -or !($stats -match '^lavfi.signalstats.YMIN=0$') -or !($stats -match '^lavfi.signalstats.YMAX=255$')) {
        throw "Expected transparent and opaque pixels: $key"
    }
}
foreach ($key in $seen.Keys) {
    $path = Join-Path $dest "cast/$key.webp"
    New-Item -ItemType Directory -Force (Split-Path -Parent $path) | Out-Null
    Copy-Item -LiteralPath (Join-Path $AssetRoot $seen[$key].path) -Destination $path
}
"Staged $($seen.Count) reviewed poses to $dest."

