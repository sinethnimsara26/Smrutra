param(
    [Parameter(Mandatory)][string]$Manifest,
    [Parameter(Mandatory)][string]$AssetRoot
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root = (Resolve-Path -LiteralPath $AssetRoot).Path
$map = Get-Content -LiteralPath (Join-Path $PSScriptRoot '../assets/cast/lead-map.json') -Raw | ConvertFrom-Json
$list = Get-Content -LiteralPath $Manifest -Raw | ConvertFrom-Json
if ($list.schema -ne 1 -or @($list.assets).Count -lt 1) { throw 'Expected a nonempty v1 asset manifest.' }
$guideSource = Get-Content -LiteralPath (Join-Path $PSScriptRoot '../android/app/src/main/java/com/smrutra/app/Experience.kt') -Raw
$guideIds = [regex]::Matches($guideSource, 'Guide\("([^"]+)"') | ForEach-Object { $_.Groups[1].Value }
foreach ($lead in 'lead_male','lead_female') {
    if ($map.$lead.guide -cnotin $guideIds) { throw "Invalid guide ID for $lead." }
}
if ($map.lead_male.guide -ceq $map.lead_female.guide) { throw 'Lead guide IDs must differ.' }
$keys = @{}
foreach ($asset in $list.assets) {
    if ($asset.character -cnotin @('lead_male','lead_female') -or
        $asset.outfit -cnotmatch '^[a-z][a-z0-9_]*$' -or $asset.expression -cnotmatch '^[a-z][a-z0-9_.]*$' -or
        $asset.variant -cnotin @('full_pose','layered') -or ($asset.revision -isnot [int] -and $asset.revision -isnot [long]) -or $asset.revision -lt 1) {
        throw 'Invalid character, outfit, expression, variant or revision.'
    }
    if ($asset.stage -cnotin @('fixture','approved') -or [string]::IsNullOrWhiteSpace($asset.provenance) -or
        [string]::IsNullOrWhiteSpace($asset.rights)) { throw 'Missing stage, provenance or rights.' }
    $key = "$($asset.character)/$($asset.outfit)/$($asset.expression)/$($asset.variant)"
    if ($keys.ContainsKey($key)) { throw "Duplicate asset $key." }
    $keys[$key] = $asset

    $format = [IO.Path]::GetExtension($asset.path)
    if ($asset.path -cnotmatch '^(derivatives|fixtures)/[a-zA-Z0-9_/.-]+\.(png|webp)$' -or
        ($asset.path -split '/') -contains '..' -or ($asset.path -split '/') -contains '.' -or
        ($asset.stage -eq 'approved' -and !$asset.path.StartsWith('derivatives/'))) { throw "Unsafe path or stage for $key." }
    if (($asset.anchor.x -isnot [ValueType]) -or ($asset.anchor.y -isnot [ValueType]) -or
        ($asset.anchor.x -notmatch '^\d+(\.\d+)?$') -or ($asset.anchor.y -notmatch '^\d+(\.\d+)?$') -or
        $asset.anchor.x -lt 0 -or $asset.anchor.x -gt 1 -or $asset.anchor.y -lt 0 -or $asset.anchor.y -gt 1) {
        throw "Invalid normalized anchor for $key."
    }
    $path = $root
    foreach ($part in $asset.path.Split('/')) {
        $path = Join-Path $path $part
        $node = Get-Item -LiteralPath $path
        if ($node.Attributes -band [IO.FileAttributes]::ReparsePoint) { throw "Linked asset path at $key." }
    }
    if ($asset.sha256 -cnotmatch '^[a-f0-9]{64}$' -or (Get-FileHash -LiteralPath $path).Hash -ine $asset.sha256) {
        throw "Hash mismatch for $key."
    }
    if ($format -eq '.png') {
        $im = [Drawing.Image]::FromFile($path)
        try {
            $size = @($im.Width, $im.Height)
            if ($im.RawFormat.Guid -ne [Drawing.Imaging.ImageFormat]::Png.Guid) { throw "Expected PNG for $key." }
        } finally { $im.Dispose() }
    } else {
        $size = (& ffprobe -v error -select_streams v:0 -show_entries stream=codec_name,width,height -of csv=p=0 $path) -split ','
        if ($LASTEXITCODE -ne 0 -or $size[0] -cne 'webp') { throw "Expected WebP for $key." }
        $size = @([int]$size[1], [int]$size[2])
    }
    if ($size[0] -ne $asset.width -or $size[1] -ne $asset.height) { throw "Dimension mismatch for $key." }
}
foreach ($key in $keys.Keys) {
    $asset = $keys[$key]
    if ($asset.expression -ceq 'neutral') {
        if ($null -ne $asset.fallback) { throw "Neutral cannot fall back for $key." }
        continue
    }
    $neutral = "$($asset.character)/$($asset.outfit)/neutral/$($asset.variant)"
    if ($asset.fallback -cne $neutral -or !$keys.ContainsKey($neutral)) { throw "Missing or incompatible fallback for $key." }
    $base = $keys[$neutral]
    if ($base.width -ne $asset.width -or $base.height -ne $asset.height -or $base.stage -cne $asset.stage -or
        $base.anchor.x -ne $asset.anchor.x -or $base.anchor.y -ne $asset.anchor.y) {
        throw "Incompatible fallback canvas or stage for $key."
    }
}
"Validated $($keys.Count) cast asset records."

