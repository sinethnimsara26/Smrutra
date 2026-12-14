$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$dest = Join-Path $repo 'android/app/src/main/res/drawable'
foreach ($file in Get-ChildItem (Join-Path $repo 'assets/icons') -Filter '*.svg') {
    $svg = [xml](Get-Content -Raw -LiteralPath $file.FullName)
    if ($svg.svg.viewBox -ne '0 0 24 24') { throw "Invalid viewport in $file" }
    $lines = @(
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"'
        '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">'
    )
    foreach ($element in $svg.svg.ChildNodes) {
        if ($element.LocalName -ne 'path') { throw "Expected path in $file" }
        $lines += ('    <path android:pathData="{0}" android:strokeColor="#FFFFFFFF" android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round"/>' -f $element.d)
    }
    $lines += '</vector>'
    [IO.File]::WriteAllText((Join-Path $dest ('ic_' + $file.BaseName + '.xml')), ($lines -join "`n") + "`n")
}
