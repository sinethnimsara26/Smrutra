param(
    [Parameter(Mandatory)][string]$Sheet,
    [Parameter(Mandatory)][string[]]$Ids,
    [Parameter(Mandatory)][string]$OutputDirectory,
    [switch]$WaistUp,
    [ValidateRange(0.5,1.0)][double]$WaistFraction = 0.69,
    [switch]$CleanSheetEdges
)
$ErrorActionPreference = 'Stop'
if ($Ids.Count -ne 4 -or (@($Ids | Select-Object -Unique)).Count -ne 4) {
    throw 'Provide four unique pose IDs in reading order.'
}
foreach ($id in $Ids) {
    if ($id -cnotmatch '^[a-z][a-z0-9_.]*$') { throw "Invalid pose ID: $id" }
}
$source = (Resolve-Path -LiteralPath $Sheet).Path
$dest = New-Item -ItemType Directory -Force $OutputDirectory
for ($index = 0; $index -lt 4; $index++) {
    $x = $index % 2
    $y = [int][Math]::Floor($index / 2)
    $path = Join-Path $dest.FullName ($Ids[$index] + '.webp')
    $portion = $WaistFraction.ToString([Globalization.CultureInfo]::InvariantCulture)
    $framing = if ($WaistUp) { ",crop=iw:trunc(ih*$portion/2)*2:0:0" } else { "" }
    $cleanup = if ($CleanSheetEdges) { ",crop=iw-8:ih-8:4:4,lut=a='if(lt(val,96),0,min(255,(val-96)*255/159))'" } else { "" }
    & ffmpeg -v error -n -i $source -vf "format=rgba,crop=iw/2:ih/2:ow*${x}:oh*${y}${framing}${cleanup},scale=384:384:force_original_aspect_ratio=decrease,pad=384:384:(ow-iw)/2:(oh-ih)/2:color=black@0" -frames:v 1 -c:v libwebp -lossless 1 $path
    if ($LASTEXITCODE) { throw "Could not export $path" }
}
