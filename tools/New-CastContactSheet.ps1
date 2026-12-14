param(
    [Parameter(Mandatory)][string]$AssetRoot,
    [Parameter(Mandatory)][string]$Manifest,
    [Parameter(Mandatory)][ValidateSet('lead_male','lead_female')][string]$Character,
    [Parameter(Mandatory)][string]$Output
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$rows = @((Get-Content -LiteralPath $Manifest -Raw | ConvertFrom-Json).assets |
    Where-Object { $_.character -eq $Character } | Sort-Object expression)
if (!$rows.Count) { throw 'No matching expressions.' }
$tile = 228
$step = 256
$height = [int]([Math]::Ceiling($rows.Count / 4) * $step + 42)
$bitmap = [Drawing.Bitmap]::new($tile * 4, $height)
$canvas = [Drawing.Graphics]::FromImage($bitmap)
$font = [Drawing.Font]::new('Segoe UI', 11)
try {
    $canvas.Clear([Drawing.Color]::FromArgb(24, 32, 57))
    $brush = [Drawing.Brushes]::White
    $canvas.DrawString("$Character | $($rows.Count) development poses", $font, $brush, 10, 10)
    for ($i = 0; $i -lt $rows.Count; $i++) {
        $entry = $rows[$i]
        $x = ($i % 4) * $tile
        $y = [int][Math]::Floor($i / 4) * $step + 42
        $temp = Join-Path ([IO.Path]::GetTempPath()) ("cast-" + [guid]::NewGuid() + '.png')
        try {
            & ffmpeg -v error -i (Join-Path $AssetRoot $entry.path) -frames:v 1 $temp
            if ($LASTEXITCODE) { throw "Could not decode $($entry.path)" }
            $pose = [Drawing.Image]::FromFile($temp)
            try { $canvas.DrawImage($pose, $x, $y, $tile, $tile) } finally { $pose.Dispose() }
        } finally {
            if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp }
        }
        $canvas.DrawString($entry.expression, $font, $brush, $x + 8, $y + $tile)
    }
    $bitmap.Save($Output, [Drawing.Imaging.ImageFormat]::Png)
} finally {
    $font.Dispose()
    $canvas.Dispose()
    $bitmap.Dispose()
}
