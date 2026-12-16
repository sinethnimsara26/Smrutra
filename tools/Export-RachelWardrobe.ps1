param([Parameter(Mandatory)][string]$SourceDirectory,
      [Parameter(Mandatory)][string]$AssetDirectory)

$ErrorActionPreference = 'Stop'
$SourceDirectory = (Resolve-Path -LiteralPath $SourceDirectory).Path
$AssetDirectory = (New-Item -ItemType Directory -Force $AssetDirectory).FullName
$grids = @(
    @{ File = 'mon-wed.png'; Days = @(1, 2, 3); Split = 683 },
    @{ File = 'thu-fri.png'; Days = @(4, 5); Split = 883 },
    @{ File = 'sat-sun.png'; Days = @(6, 7); Split = 861 },
    @{ File = 'mon-thu-lesson.png'; Days = @(1, 2, 3, 4); Split = 442; LessonOnly = $true },
    @{ File = 'fri-sun-lesson.png'; Days = @(5, 6, 7); Split = 510; LessonOnly = $true },
    @{ File = 'extra-reactions.png'; Days = @('crop', 'v-neck', 'beach'); Split = 512; LessonOnly = $true; ExtraTops = $true; Reactions = $true },
    @{ File = 'extra-tops.png'; Days = @('crop', 'v-neck', 'beach'); Split = 513; LessonOnly = $true; ExtraTops = $true }
)
$pathPoses = @('wave','plead')
$positive = @('thumb','plead','surprise','clap')
$expressive = @('reflect','wink','pout','laugh')
$grids += @(
    @{ File='add8.png'; Days=1..4; Poses=@('ready','cheer'); Cuts=@(445); LessonOnly=$true },
    @{ File='add9.png'; Days=5..7; Poses=@('ready','cheer'); Cuts=@(511); LessonOnly=$true },
    @{ File='add1.png'; Days=1..3; Poses=$pathPoses; Cuts=@(710) },
    @{ File='add2.png'; Days=4..5; Poses=$pathPoses; Cuts=@(887) },
    @{ File='add3.png'; Days=6..7; Poses=$pathPoses; Cuts=@(870) },
    @{ File='add4.png'; Days=1..4; Poses=$positive; Cuts=@(313,626,940); LessonOnly=$true },
    @{ File='add5.png'; Days=5..7; Poses=$positive; Cuts=@(303,598,890); LessonOnly=$true },
    @{ File='add6.png'; Days=1..4; Poses=$expressive; Cuts=@(311,620,940); LessonOnly=$true },
    @{ File='add7.png'; Days=5..7; Poses=$expressive; Cuts=@(362,726,1087); LessonOnly=$true }
)
$manifest = @()
foreach ($grid in $grids) {
    $source = Join-Path $SourceDirectory $grid.File
    $size = (& ffprobe -v error -show_entries stream=width,height,pix_fmt -of csv=p=0 $source).Split(',')
    if ($LASTEXITCODE -or $size[2] -ne 'rgba') { throw "Expected alpha in $source" }
    $width = [int]$size[0]
    $height = [int]$size[1]
    for ($column = 0; $column -lt $grid.Days.Count; $column++) {
        $day = $grid.Days[$column]
        $folder = if ($grid.ExtraTops) { Join-Path (Split-Path $AssetDirectory) "lesson-looks" }
            else { Join-Path $AssetDirectory "$day" }
        $dayDir = (New-Item -ItemType Directory -Force $folder).FullName
        $left = [int][Math]::Floor($column * $width / $grid.Days.Count)
        $right = [int][Math]::Floor(($column + 1) * $width / $grid.Days.Count)
        $poses = if ($grid.Poses) { $grid.Poses } elseif ($grid.Reactions) { @('support', 'think') } elseif ($grid.ExtraTops) { @('plead','cheer') } elseif ($grid.LessonOnly) { @('think', 'support') } else { @('ready', 'cheer') }
        foreach ($pose in $poses) {
            $first = $pose -eq $poses[0]
            $top = if ($first) { 0 } else { $grid.Split }
            $bottom = if ($first) { $grid.Split } else { $height }
            if ($grid.Cuts) {
                $edges = @(0) + $grid.Cuts + @($height)
                $row = [array]::IndexOf($poses, $pose)
                $top = $edges[$row]
                $bottom = $edges[$row + 1]
            }
            $inputCell = "format=rgba,crop=$($right-$left):$($bottom-$top):${left}:${top}:exact=1"
            $stats = & ffmpeg -hide_banner -i $source -vf "$inputCell,alphaextract,bbox=min_val=100" -frames:v 1 -f null NUL 2>&1
            $bounds = [regex]::Match(($stats -join "`n"), 'x1:(\d+) x2:(\d+) y1:(\d+) y2:(\d+)')
            if (!$bounds.Success) { throw "No alpha bounds in $source day $day $pose" }
            $g = $bounds.Groups
            $x = [Math]::Max(0, [int]$g[1].Value - 3)
            $y = [Math]::Max(0, [int]$g[3].Value - 3)
            $w = [Math]::Min($right - $left, [int]$g[2].Value + 4) - $x
            $h = [Math]::Min($bottom - $top, [int]$g[4].Value + 4) - $y
            if ($w -lt 80 -or $h -lt 250) { throw "Small silhouette in $source day $day $pose" }
            $trim = "$inputCell,crop=${w}:${h}:${x}:${y}:exact=1,lut=a='if(lt(val,96),0,min(255,(val-96)*255/159))'"
            $framings = if ($grid.LessonOnly) { 'lesson' } else { 'path' }
            foreach ($framing in $framings) {
                $name = if ($grid.ExtraTops) { "$day-$pose.webp" } else { "$framing-$pose.webp" }
                $file = Join-Path $dayDir $name
                $frame = if ($framing -eq 'path') {
                    'scale=352:560:force_original_aspect_ratio=decrease,pad=352:560:(ow-iw)/2:(oh-ih)/2:color=black@0'
                } else {
                    'scale=384:384:force_original_aspect_ratio=decrease,pad=384:384:(ow-iw)/2:(oh-ih)/2:color=black@0'
                }
                & ffmpeg -v error -y -i $source -vf "$trim,$frame" -frames:v 1 -c:v libwebp -lossless 1 $file
                if ($LASTEXITCODE) { throw "Could not export $file" }
                $manifest += @{
                    frame = 0; weekday = if ($grid.ExtraTops) { $null } else { $day }
                    look = if ($grid.ExtraTops) { $day } else { $null }
                    framing = $framing; pose = $pose; source = $grid.File
                    sha256 = (Get-FileHash $file).Hash.ToLowerInvariant()
                }
            }
        }
    }
}
$manifest | ConvertTo-Json | Set-Content (Join-Path $AssetDirectory 'manifest.json') -Encoding utf8NoBOM
# Preserve the common baseline and scale across all six animation cels.
$motion = New-Item -Force -Type Directory (Join-Path (Split-Path $AssetDirectory) 'motion')
$sheet = Join-Path $motion.FullName 'victory.webp'
& ffmpeg -v error -y -i (Join-Path $SourceDirectory 'victory.png') -vf "format=rgba,lut=a='if(lt(val,96),0,min(255,(val-96)*255/159))',scale=864:576" -frames:v 1 -c:v libwebp -lossless 1 $sheet
if ($LASTEXITCODE) { throw 'Victory frame export failed' }
# Each square has transparent gutters. Align the nine waistlines before packing.
$settle = Join-Path $motion.FullName 'settle.webp'
$cuts = foreach ($i in 0..8) {
    $x = 5 + ($i % 3) * 418
    $y = 5 + [math]::Floor($i / 3) * 418
    "[0:v]crop=408:390:${x}:${y},scale=288:288[c$i]"
}
$graph = ($cuts -join ';') + ";[c0][c1][c2]hstack=3[a];[c3][c4][c5]hstack=3[b];[c6][c7][c8]hstack=3[c];[a][b][c]vstack=3,format=rgba,lut=a='if(lt(val,96),0,min(255,(val-96)*255/144))'"
& ffmpeg -v error -y -i (Join-Path $SourceDirectory 'settle.png') -filter_complex $graph -frames:v 1 -c:v libwebp -lossless 1 $settle
if ($LASTEXITCODE) { throw 'Could not export Rachel settling poses' }
