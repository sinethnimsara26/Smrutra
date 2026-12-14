$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$dest = New-Item -Force -ItemType Directory (Join-Path $repo 'android/app/src/main/res/raw')
$rate = 22050
$patterns = [ordered]@{
    correct = @(660, 880)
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
