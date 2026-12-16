$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$dest = New-Item -Force -ItemType Directory (Join-Path $repo 'android/app/src/main/res/raw')
$rate = 22050
$patterns = [ordered]@{
    correct = @(1479.98, 1864.66)
    assisted = @(494, 659)
    missed = @(392, 330)
    hint = @(784)
    next = @(523)
    complete = @(523, 659, 784)
    achievement = @(587, 740, 880)
    level_up = @(523, 659, 784, 1047)
}
foreach ($name in $patterns.Keys) {
    $notes = $patterns[$name]
    $duration = if ($notes.Count -eq 1) { 0.055 } else { 0.092 }
    $length = [int]($rate * $duration)
    $dataBytes = 2 * $length * $notes.Count
    if ($name -eq 'correct') { $dataBytes = 2 * $rate }
    $stream = [IO.File]::Create((Join-Path $dest.FullName "cue_$name.wav"))
    $writer = [IO.BinaryWriter]::new($stream)
    try {
        $writer.Write([Text.Encoding]::ASCII.GetBytes('RIFF'))
        $writer.Write([int](36 + $dataBytes))
        $writer.Write([Text.Encoding]::ASCII.GetBytes('WAVEfmt '))
        $writer.Write([int]16)
        $writer.Write([int16]1)
        $writer.Write([int16]1)
        $writer.Write([int]$rate)
        $writer.Write([int]($rate * 2))
        $writer.Write([int16]2)
        $writer.Write([int16]16)
        $writer.Write([Text.Encoding]::ASCII.GetBytes('data'))
        $writer.Write([int]$dataBytes)
        if ($name -eq 'correct') {
            # Overlapping glass tones with a soft body and two quieter water drops.
            for ($i = 0; $i -lt $rate; $i++) {
                $mix = 0.0
                for ($j = 0; $j -lt 2; $j++) {
                    $t = $i / $rate - $j * 0.115
                    if ($t -lt 0) { continue }
                    $p = 2 * [Math]::PI * $notes[$j] * ($t - 0.00035 * (1 - [Math]::Exp(-110 * $t)))
                    $env = (1 - [Math]::Exp(-420 * $t)) * [Math]::Exp(-7.8 * [Math]::Max(0.0, $t - 0.062))
                    $mix += $env * (0.24 * [Math]::Sin($p) + 0.083 * [Math]::Sin($p/2) + 0.05 * [Math]::Sin($p/4) + 0.027 * [Math]::Sin(1.501*$p))
                    $u = $i / $rate - 0.32 - $j * 0.18
                    if ($u -gt 0 -and $u -lt 0.12) {
                        $drop = 2 * [Math]::PI * ((295 - 25*$j)*$u + 440*$u*$u)
                        $mix += 0.062 * [Math]::Pow([Math]::Sin([Math]::PI*$u/0.12),2) * ([Math]::Sin($drop) + 0.5*[Math]::Sin(1.5*$drop))
                    }
                }
                $writer.Write([int16](32767 * $mix * [Math]::Min(1.0, ($rate-$i)/500.0)))
            }
            continue
        }
        foreach ($frequency in $notes) {
            for ($i = 0; $i -lt $length; $i++) {
                $phase = 2 * [Math]::PI * $frequency * $i / $rate
                $envelope = [Math]::Pow([Math]::Sin([Math]::PI * $i / $length), 2)
                $sample = 7200 * $envelope * (0.83 * [Math]::Sin($phase) + 0.17 * [Math]::Sin($phase * 2))
                $writer.Write([int16]$sample)
            }
        }
    } finally { $writer.Dispose() }
}
