$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$testRoot = Join-Path ([IO.Path]::GetTempPath()) ("smrutra-cast-" + [guid]::NewGuid())
$fixture = New-Item -ItemType Directory (Join-Path $testRoot 'fixtures') -Force
$png = Join-Path $fixture.FullName 'test.png'
$manifest = Join-Path $testRoot 'manifest.json'
try {
    $im = [Drawing.Bitmap]::new(16, 32)
    try { $im.Save($png, [Drawing.Imaging.ImageFormat]::Png) } finally { $im.Dispose() }
    $neutral = @{
        character = 'lead_male'; outfit = 'everyday'; expression = 'neutral'; variant = 'full_pose'
        stage = 'fixture'; revision = 1; anchor = @{ x = 0.5; y = 0.9 }; width = 16; height = 32
        path = 'fixtures/test.png'; sha256 = (Get-FileHash -LiteralPath $png).Hash.ToLowerInvariant()
        provenance = 'Generated blank test fixture'; rights = 'Synthetic test fixture'; fallback = $null
    }
    $pose = $neutral.Clone()
    $pose.expression = 'skeptical'
    $pose.fallback = 'lead_male/everyday/neutral/full_pose'

    function Invoke-ManifestCheck($assets, [string]$expectedError) {
        @{ schema = 1; assets = $assets } | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $manifest
        $problem = $null
        try { & (Join-Path $PSScriptRoot 'Test-CastAssets.ps1') -Manifest $manifest -AssetRoot $testRoot | Out-Host }
        catch { $problem = $_.Exception.Message }
        if ([string]::IsNullOrEmpty($expectedError) -and $problem) { throw $problem }
        if ($expectedError -and $problem -notlike "*$expectedError*") { throw "Expected $expectedError, got $problem" }
    }

    Invoke-ManifestCheck @($neutral, $pose) ''
    Invoke-ManifestCheck @($pose) 'incompatible fallback'
    Invoke-ManifestCheck @($neutral, $neutral) 'Duplicate'
    $bad = $pose.Clone(); $bad.path = 'fixtures/missing.png'
    Invoke-ManifestCheck @($neutral, $bad) 'missing.png'
    $bad = $pose.Clone(); $bad.path = 'fixtures/../test.png'
    Invoke-ManifestCheck @($neutral, $bad) 'Unsafe path'
    $bad = $pose.Clone(); $bad.sha256 = 'a' * 64
    Invoke-ManifestCheck @($neutral, $bad) 'Hash mismatch'
    $bad = $pose.Clone(); $bad.width = 17
    Invoke-ManifestCheck @($neutral, $bad) 'Dimension mismatch'
    $bad = $pose.Clone(); $bad.anchor = @{x = 0.7; y = 0.9}
    Invoke-ManifestCheck @($neutral, $bad) 'Incompatible fallback canvas'
    $bad = $pose.Clone(); $bad.outfit = 'weekend'
    Invoke-ManifestCheck @($neutral, $bad) 'incompatible fallback'
    'PASS 9 cast pipeline cases.'
} finally {
    foreach ($path in @($manifest, $png, $fixture.FullName, $testRoot)) {
        if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
    }
}
