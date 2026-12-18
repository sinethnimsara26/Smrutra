param([Parameter(Mandatory)][string]$SourceDirectory,
      [string]$Destination = "android/app/build/localCastAssets/cast/idle",
      [int[]]$Days = (1..7))
$ErrorActionPreference = 'Stop'
New-Item -ItemType Directory -Force $Destination | Out-Null
foreach ($day in $Days) {
    $source = Join-Path $SourceDirectory "$day.png"
    $size = & ffprobe -v error -show_entries stream=width,height,pix_fmt -of csv=p=0 $source
    if ($size -ne '1024,1536,rgba') {throw "Unexpected grid $source $size"}
    $branches = (0..29 | ForEach-Object {"[s$_]"}) -join ''
    $filter = "[0:v]split=30$branches;"
    $tiles = ''
    $positions = @()
    for ($i=0; $i -lt 30; $i++) {
        $col = $i % 6
        $row = [int][math]::Floor($i / 6)
        $x = @(16,177,342,510,678,846)[$col]
        $y = @(8,318,628,928,1228)[$row]
        $w = @(158,162,164,165,165,168)[$col]
        $pad = @(1,6,6,8,7,8)[$col]
        if ($row -ge 3) { $pad = (180-$w)/2 }
        $filter += "[s$i]crop=${w}:300:${x}:${y},pad=180:304:${pad}:2:color=black@0[t$i];"
        $tiles += "[t$i]"
        $positions += "$($col*180)_$($row*304)"
    }
    $filter += "${tiles}xstack=inputs=30:layout=$($positions -join '|')"
    & ffmpeg -v error -y -i $source -filter_complex $filter -frames:v 1 -c:v libwebp -pix_fmt bgra -lossless 1 "$Destination/$day.webp"
    if ($LASTEXITCODE) {throw "Cannot export day $day"}
}
