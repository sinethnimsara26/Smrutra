param([Parameter(Mandatory)][string]$SourceDirectory,
      [string]$Destination = "android/app/build/localCastAssets/cast/ratings")
$ErrorActionPreference = "Stop"
New-Item -Force -ItemType Directory $Destination | Out-Null
$poses = "think","ready","again","hard","good","easy"
$looks = "crop","beach","v-neck","coral","cobalt"
foreach ($look in $looks) {
    $i = [array]::IndexOf($looks, $look)
    foreach ($pose in $poses) {
        $j = [array]::IndexOf($poses, $pose)
        if ($i -eq 4) {
            $sheet = "cobalt"
            $x = 512 * ($j % 3)
            $y = 512 * [math]::Floor($j / 3) + 9
            $crop = "512:488"
        } elseif ($j -lt 2) {
            $sheet = "prompts"
            $x = [math]::Floor($i * 443.5)
            $y = 444 * $j
            $crop = "443:440"
        } else {
            $sheet = "reactions"
            $x = [math]::Floor(($j - 2) * 313.5)
            $y = [math]::Floor($i * 313.5)
            $crop = "313:313"
        }
        $source = Join-Path $SourceDirectory "$sheet.png"
        $filter = "crop=${crop}:${x}:${y},scale=-1:300:flags=lanczos,pad=320:320:(ow-iw)/2:20:color=black@0"
        $file = Join-Path $Destination "$look-$pose.webp"
        & ffmpeg -v error -y -i $source -vf $filter -c:v libwebp -quality 94 $file
        if ($LASTEXITCODE -or (& ffprobe -v error -show_entries stream=width,height,pix_fmt -of csv=p=0 $file) -notmatch '^320,320,(yuva420p|argb)') {
            throw "Invalid transparent portrait $file"
        }
    }
}
