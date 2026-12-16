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
        $poses = if ($grid.Reactions) { @('support', 'think') } elseif ($grid.ExtraTops) { @('plead','cheer') } elseif ($grid.LessonOnly) { @('think', 'support') } else { @('ready', 'cheer') }
        foreach ($pose in $poses) {
            $first = $pose -eq $poses[0]
            $top = if ($first) { 0 } else { $grid.Split }
            $bottom = if ($first) { $grid.Split } else { $height }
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
            $framings = if ($grid.LessonOnly) { @('lesson') } else { @('path','lesson') }
            foreach ($framing in $framings) {
                $name = if ($grid.ExtraTops) { "$day-$pose.webp" } else { "$framing-$pose.webp" }
                $file = Join-Path $dayDir $name
                $frame = if ($framing -eq 'path') {
                    'scale=352:560:force_original_aspect_ratio=decrease,pad=352:560:(ow-iw)/2:(oh-ih)/2:color=black@0'
                } elseif ($grid.LessonOnly) {
                    'scale=384:384:force_original_aspect_ratio=decrease,pad=384:384:(ow-iw)/2:(oh-ih)/2:color=black@0'
                } else {
                    $waist = [int][Math]::Round($h * $(if ($pose -eq 'ready') { .43 } else { .47 }))
                    "crop=iw:${waist}:0:0:exact=1,scale=384:384:force_original_aspect_ratio=decrease,pad=384:384:(ow-iw)/2:(oh-ih)/2:color=black@0"
                }
                & ffmpeg -v error -y -i $source -vf "$trim,$frame" -frames:v 1 -c:v libwebp -lossless 1 $file
                if ($LASTEXITCODE) { throw "Could not export $file" }
                $manifest += @{
                    weekday = if ($grid.ExtraTops) { $null } else { $day }
                    look = if ($grid.ExtraTops) { $day } else { $null }
                    framing = $framing; pose = $pose; source = $grid.File
                    sha256 = (Get-FileHash $file).Hash.ToLowerInvariant()
                }
            }
        }
    }
}
$manifest | ConvertTo-Json | Set-Content (Join-Path $AssetDirectory 'manifest.json') -Encoding utf8NoBOM
