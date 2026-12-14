param([Parameter(Mandatory)][string]$InputPose, [Parameter(Mandatory)][string]$OutputPose)
$ErrorActionPreference = 'Stop'
$source = (Resolve-Path -LiteralPath $InputPose).Path
$scan = & ffmpeg -hide_banner -i $source -vf 'format=rgba,alphaextract,bbox=min_val=40' -frames:v 1 -f null NUL 2>&1 | ForEach-Object ToString
if ($LASTEXITCODE) { throw 'Could not inspect portrait bounds.' }
$match = [regex]::Match(($scan -join ' '), 'x1:(\d+) x2:(\d+) y1:(\d+) y2:(\d+)')
if (!$match.Success) { throw 'Portrait has no visible bounds.' }
# Preserve a four-pixel edge margin within the existing 384 px canvas.
$left = [Math]::Max(0, [int]$match.Groups[1].Value - 4)
$right = [Math]::Min(384, [int]$match.Groups[2].Value + 5)
$top = [Math]::Max(0, [int]$match.Groups[3].Value - 4)
$bottom = [Math]::Min(384, [int]$match.Groups[4].Value + 5)
$crop = "crop=$($right-$left):$($bottom-$top):${left}:$top"
& ffmpeg -v error -n -i $source -vf "format=rgba,$crop,scale=360:336:force_original_aspect_ratio=decrease,pad=384:384:(ow-iw)/2:368-ih:color=black@0" -frames:v 1 -c:v libwebp -lossless 1 $OutputPose
if ($LASTEXITCODE) { throw 'Could not normalize portrait canvas.' }
