param(
    [Parameter(Mandatory)] [string] $Sdk,
    [string] $Gradle = "$PSScriptRoot/gradlew.bat",
    [switch] $DeviceTests,
    [switch] $Release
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
    $tasks = @(':app:testDebugUnitTest', ':app:assembleDebug')
    if ($DeviceTests) { $tasks += ':app:connectedDebugAndroidTest' }
    if ($Release) { $tasks += ':app:assembleRelease' }
    & $Gradle -p $PSScriptRoot --console=plain --max-workers=4 @tasks
    if ($LASTEXITCODE) { throw 'Gradle build/verification failed' }
} finally {
    Pop-Location
}
