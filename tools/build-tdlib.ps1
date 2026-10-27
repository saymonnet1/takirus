# Builds libtdjni.so for one Android ABI and installs it into libtd/src/main/libs/<abi>.
#
#   powershell -ExecutionPolicy Bypass -File .\tools\build-tdlib.ps1 -Abi arm64-v8a
#   powershell -ExecutionPolicy Bypass -File .\tools\build-tdlib.ps1 -Abi armeabi-v7a
#
# Prerequisites (all local, no MSYS2):
#   * Android SDK + NDK 27.0.12077973 + CMake 3.22.1 (from the SDK manager)
#   * MinGW toolchain with ninja on PATH          -> $Work\mingw64\bin
#   * gperf                                        -> $Work\gperf\bin
#   * TDLib sources (git clone tdlib/td)           -> $Work\td
#   * android_openssl.zip (KDAB ssl_3 prebuilts)   -> $Work\android_openssl.zip
#
# The script is idempotent: existing OpenSSL prefixes and build directories are reused.
#
# Note on the archive layout: per-ABI directories hold only the static libraries,
# while the headers are shared in ssl_3/include. The per-ABI "include" entry is a
# git symlink, so it must be ignored and the shared directory extracted instead.

param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('arm64-v8a', 'armeabi-v7a')]
    [string]$Abi,

    [string]$Work = "$env:USERPROFILE\tdlib-build",
    [string]$TdSrc = "$env:USERPROFILE\tdlib-build\td",
    [string]$Sdk = "$env:LOCALAPPDATA\Android\Sdk",
    [string]$NdkVersion = "27.0.12077973",
    [string]$CmakeVersion = "3.22.1",
    [string]$ApiLevel = "26"
)

$ErrorActionPreference = "Stop"

$ndk = Join-Path $Sdk "ndk\$NdkVersion"
$cmake = Join-Path $Sdk "cmake\$CmakeVersion\bin\cmake.exe"
$buildDir = Join-Path $TdSrc "example\android\build-$Abi"
$prefix = Join-Path $Work "openssl\$Abi"
$repoLibs = Join-Path $PSScriptRoot "..\libtd\src\main\libs\$Abi"

foreach ($p in @($ndk, $cmake, $TdSrc)) {
    if (-not (Test-Path $p)) { throw "Not found: $p" }
}

$env:PATH = "$Sdk\cmake\$CmakeVersion\bin;$Work\mingw64\bin;$Work\gperf\bin;$env:PATH"

# ------------------------------------------------------------------ OpenSSL
$haveLibs = Test-Path (Join-Path $prefix "lib\libcrypto.a")
$haveHeaders = Test-Path (Join-Path $prefix "include\openssl\ssl.h")

if (-not ($haveLibs -and $haveHeaders)) {
    $zipPath = Join-Path $Work "android_openssl.zip"
    if (-not (Test-Path $zipPath)) { throw "Missing $zipPath (KDAB android_openssl, branch ssl_3)" }

    Write-Host "Extracting OpenSSL $Abi..." -ForegroundColor Cyan
    New-Item -ItemType Directory -Force -Path (Join-Path $prefix "lib") | Out-Null
    New-Item -ItemType Directory -Force -Path (Join-Path $prefix "include") | Out-Null

    # A previous run may have left the symlink entry as a file named "include".
    $stale = Join-Path $prefix "include"
    if (Test-Path $stale -PathType Leaf) { Remove-Item $stale -Force }

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($zipPath)
    try {
        $libsMarker = "android_openssl-master/ssl_3/$Abi/"
        $incMarker = "android_openssl-master/ssl_3/include/"

        foreach ($entry in $zip.Entries) {
            if ($entry.FullName.EndsWith("/")) { continue }

            if ($entry.FullName.StartsWith($incMarker)) {
                $relative = $entry.FullName.Substring($incMarker.Length)
                if ($relative.Length -eq 0) { continue }
                $target = Join-Path (Join-Path $prefix "include") $relative
                New-Item -ItemType Directory -Force -Path (Split-Path $target) | Out-Null
                [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $true)
                continue
            }

            if ($entry.FullName.StartsWith($libsMarker)) {
                $relative = $entry.FullName.Substring($libsMarker.Length)
                if ($relative -ne "libcrypto.a" -and $relative -ne "libssl.a") { continue }
                $target = Join-Path (Join-Path $prefix "lib") $relative
                [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $true)
            }
        }
    } finally {
        $zip.Dispose()
    }
}

if (-not (Test-Path (Join-Path $prefix "lib\libcrypto.a"))) {
    throw "OpenSSL libraries for $Abi are missing: $prefix\lib"
}
if (-not (Test-Path (Join-Path $prefix "include\openssl\ssl.h"))) {
    throw "OpenSSL headers are missing: $prefix\include"
}

# ---------------------------------------------------------------- configure
New-Item -ItemType Directory -Force -Path $buildDir | Out-Null
$configureLog = Join-Path $env:TEMP "tdlib-configure-$Abi.log"

Write-Host "Configuring $Abi in $buildDir..." -ForegroundColor Cyan
$configureArgs = @(
    "-DCMAKE_TOOLCHAIN_FILE=$ndk\build\cmake\android.toolchain.cmake",
    "-DOPENSSL_ROOT_DIR=$prefix",
    "-DCMAKE_BUILD_TYPE=Release",
    "-GNinja",
    "-DANDROID_ABI=$Abi",
    "-DANDROID_STL=c++_static",
    "-DANDROID_PLATFORM=android-$ApiLevel",
    ".."
)

Push-Location $buildDir
# cmake prints warnings to stderr; with Stop they would abort the script.
$nativeErrors = $ErrorActionPreference
$ErrorActionPreference = "Continue"
try {
    & $cmake @configureArgs *> $configureLog
    $configureExit = $LASTEXITCODE
    if ($configureExit -ne 0 -or (Select-String -LiteralPath $configureLog -Pattern "CMake Error" -Quiet)) {
        Get-Content $configureLog -Tail 25
        throw "cmake configure failed, see $configureLog"
    }

    # ------------------------------------------------------------------ build
    $buildLog = Join-Path $env:TEMP "tdlib-build-$Abi.log"
    Write-Host "Building tdjni (log: $buildLog)..." -ForegroundColor Cyan
    & $cmake --build . --target tdjni --parallel 4 *> $buildLog
    $buildExit = $LASTEXITCODE
    if ($buildExit -ne 0) {
        Get-Content $buildLog -Tail 30
        throw "cmake build failed, see $buildLog"
    }
} finally {
    $ErrorActionPreference = $nativeErrors
    Pop-Location
}

# ------------------------------------------------------------------- install
$so = Join-Path $buildDir "libtdjni.so"
if (-not (Test-Path $so)) { throw "Build finished but $so is missing" }

$strip = Join-Path $ndk "toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-strip.exe"
$stripped = Join-Path $buildDir "libtdjni-stripped.so"
Copy-Item $so $stripped -Force
if (Test-Path $strip) {
    $ErrorActionPreference = "Continue"
    & $strip --strip-unneeded $stripped
}

New-Item -ItemType Directory -Force -Path $repoLibs | Out-Null
Copy-Item $stripped (Join-Path $repoLibs "libtdjni.so") -Force

$installed = Get-Item (Join-Path $repoLibs "libtdjni.so")
Write-Host ""
Write-Host ("installed {0} -> {1} ({2:N1} MB)" -f $Abi, $installed.FullName, ($installed.Length / 1MB)) -ForegroundColor Green
