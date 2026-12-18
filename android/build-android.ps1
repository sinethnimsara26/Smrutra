param(
    [Parameter(Mandatory)] [string] $Sdk,
    [string] $Gradle = "$PSScriptRoot/gradlew.bat",
    [switch] $DeviceTests,
    [switch] $Release,
    [string] $JourneyPortrait,
    [string] $JourneyReactionPortrait
)

$ErrorActionPreference = 'Stop'
$env:ANDROID_HOME = (Resolve-Path $Sdk).Path
$ndk = Join-Path $env:ANDROID_HOME 'ndk/27.2.12479018'
$linker = Join-Path $ndk 'toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android26-clang.cmd'
if (-not (Test-Path -LiteralPath $linker)) { throw "NDK r27c ARM64 linker missing: $linker" }
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = $linker
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS = '-C link-arg=-Wl,-z,max-page-size=16384'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $metadata = cargo metadata --format-version 1 --no-deps --locked | ConvertFrom-Json
    if ($LASTEXITCODE) { throw 'Cargo metadata failed' }
    cargo build --locked --release -p smrutra-android --target aarch64-linux-android
    if ($LASTEXITCODE) { throw 'Android Rust link failed' }
    $jni = New-Item -ItemType Directory -Force "$PSScriptRoot/app/build/rustJni/arm64-v8a"
    Copy-Item -LiteralPath (Join-Path $metadata.target_directory 'aarch64-linux-android/release/libsmrutra_android.so') -Destination $jni.FullName
    $assets = New-Item -ItemType Directory -Force "$PSScriptRoot/app/build/rustAssets"
    Copy-Item -LiteralPath licenses/FSRS-BSD-3-Clause.txt -Destination $assets.FullName
    $asset = Join-Path $assets.FullName 'demo.smrpack'
    $stage = Join-Path $assets.FullName ([guid]::NewGuid().ToString() + '.tmp')
    cargo run --locked -p smrutra -- pack specs/fixtures/demo-v1.json $stage --package-id c84db6f4-83ef-4a6d-bc42-3c3bd04a2cf9
    if ($LASTEXITCODE) { throw 'Demo package build failed' }
    Move-Item -LiteralPath $stage -Destination $asset -Force
    $learningAsset = Join-Path $assets.FullName 'learning-demo.smrpack'
    $learningTemp = Join-Path $assets.FullName ([guid]::NewGuid().ToString() + '.tmp')
    cargo run --locked -p smrutra -- pack specs/fixtures/learning-demo-v2.json $learningTemp --package-id 27780041-afc8-42c6-b318-5f7ecbfeb048
    if ($LASTEXITCODE) { throw 'Learning sample build failed' }
    Move-Item -LiteralPath $learningTemp -Destination $learningAsset -Force
    $recognitionAsset = Join-Path $assets.FullName 'recognition-demo.smrpack'
    $recognitionTemp = Join-Path $assets.FullName ([guid]::NewGuid().ToString() + '.tmp')
    cargo run --locked -p smrutra -- pack specs/fixtures/recognition-demo-v2.json $recognitionTemp --package-id a6c644c8-f2a1-4e25-ad6b-a92eaf291cad
    if ($LASTEXITCODE) { throw 'Recognition sample build failed' }
    Move-Item -LiteralPath $recognitionTemp -Destination $recognitionAsset -Force
    & {
        $demoAssets = New-Item -ItemType Directory -Force "$PSScriptRoot/app/build/journeyDemoAssets"
        $demoTemp = Join-Path $demoAssets.FullName ([guid]::NewGuid().ToString() + '.tmp')
        cargo run --locked -p smrutra -- pack specs/fixtures/journey-demo-hindi-v2.json $demoTemp --package-id 5aacea38-f6dd-4a28-9f76-cae9f5850e92
        if ($LASTEXITCODE) { throw 'Hindi journey demo build failed' }
        Move-Item -LiteralPath $demoTemp -Destination (Join-Path $demoAssets.FullName 'journey-hindi.smrpack') -Force
    }
    if ($JourneyPortrait) {
        $portrait = Get-Item -LiteralPath $JourneyPortrait
        if ($portrait.Extension -ne '.webp' -or $portrait.Length -gt 512KB) {
            throw 'Journey portrait must be a WebP no larger than 512 KiB.'
        }
        $cast = New-Item -ItemType Directory -Force "$PSScriptRoot/app/build/localCastAssets/cast/recall"
        Copy-Item -LiteralPath $portrait.FullName -Destination (Join-Path $cast.FullName 'journey.full.webp')
    }
    if ($JourneyReactionPortrait) {
        $reaction = Get-Item -LiteralPath $JourneyReactionPortrait
        if ($reaction.Extension -ne '.webp' -or $reaction.Length -gt 512KB) {
            throw 'Journey reaction portrait must be a WebP no larger than 512 KiB.'
        }
        $cast = New-Item -ItemType Directory -Force "$PSScriptRoot/app/build/localCastAssets/cast/recall"
        Copy-Item -LiteralPath $reaction.FullName -Destination (Join-Path $cast.FullName 'journey.reaction.webp')
    }
    $tasks = @(':app:testDebugUnitTest', ':app:assembleDebug')
    if ($DeviceTests) {
        # Connected tests may remove the target package. Only target the disposable sandbox.
        & $Gradle -p $PSScriptRoot --console=plain --max-workers=4 -PauditSandbox :app:connectedDebugAndroidTest
        if ($LASTEXITCODE) { throw 'Sandbox device verification failed' }
    }
    if ($Release) { $tasks += ':app:assembleRelease' }
    & $Gradle -p $PSScriptRoot --console=plain --max-workers=4 @tasks
    if ($LASTEXITCODE) { throw 'Gradle build/verification failed' }
    $aapt = Get-ChildItem (Join-Path $env:ANDROID_HOME 'build-tools') -Directory |
        Sort-Object { [version]$_.Name } -Descending |
        ForEach-Object { Join-Path $_.FullName 'aapt.exe' } |
        Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    if (-not $aapt) { throw 'AAPT is required to verify the APK' }
    $artifacts = @("$PSScriptRoot/app/build/outputs/apk/debug/app-debug.apk")
    if ($Release) { $artifacts += "$PSScriptRoot/app/build/outputs/apk/release/app-release-unsigned.apk" }
    foreach ($apk in $artifacts) {
        $permissions = & $aapt dump permissions $apk
        if ($LASTEXITCODE -or ($permissions -match 'android\.permission\.INTERNET')) {
            throw "Could not verify the offline manifest: $apk"
        }
        $files = & $aapt list $apk
        if ($LASTEXITCODE -or 'lib/arm64-v8a/libsmrutra_android.so' -notin $files -or
            'assets/demo.smrpack' -notin $files -or 'assets/FSRS-BSD-3-Clause.txt' -notin $files) {
            throw "Incomplete APK contents: $apk"
        }
        & $aapt dump badging $apk | Select-String "^package:|^sdkVersion:|^targetSdkVersion:|^native-code:"
        Get-FileHash -Algorithm SHA256 -LiteralPath $apk
    }
} finally {
    Pop-Location
}
