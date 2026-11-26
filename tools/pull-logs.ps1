# Pulls the Takirus logs from a connected device into a local folder.
#
#   .\tools\pull-logs.ps1                    # into %USERPROFILE%\Desktop\takirus-logs
#   .\tools\pull-logs.ps1 -OutDir C:\logs    # into a custom folder
#
# Requires adb on PATH and the debug build installed (run-as needs a debuggable app).

param(
    [string]$Package = "com.takirus.app",
    [string]$OutDir = "$env:USERPROFILE\Desktop\takirus-logs"
)

$ErrorActionPreference = "Stop"

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    Write-Host "adb not found in PATH. Add platform-tools to PATH or run adb from its folder." -ForegroundColor Red
    exit 1
}

$devices = & adb devices | Select-Object -Skip 1 | Where-Object { $_ -match "\sdevice$" }
if (-not $devices) {
    Write-Host "No device in 'device' state. Check the USB cable and the 'Allow USB debugging' dialog." -ForegroundColor Red
    exit 1
}

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
Write-Host "Saving logs to $OutDir" -ForegroundColor Cyan

# Redirect through cmd so the bytes are not re-encoded by PowerShell.
function Save-Remote([string]$remote, [string]$local, [switch]$Internal) {
    $target = Join-Path $OutDir $local
    if (Test-Path $target) { Remove-Item $target -Force }
    if ($Internal) {
        # App-private files are only readable through run-as (debuggable build).
        & cmd /c "adb exec-out run-as $Package cat `"$remote`" > `"$target`""
    } else {
        & cmd /c "adb exec-out cat `"$remote`" > `"$target`""
    }
    if ((Test-Path $target) -and (Get-Item $target).Length -gt 0) {
        Write-Host ("  {0,-24} {1,8:N0} bytes" -f $local, (Get-Item $target).Length) -ForegroundColor Green
    } else {
        if (Test-Path $target) { Remove-Item $target -Force }
        Write-Host ("  {0,-24} not present on the device" -f $local) -ForegroundColor DarkGray
    }
}

# Public (external) diagnostic log: readable without run-as.
# Android 8-9 keeps logs in /sdcard/takirus/logs, Android 10+ in the app folder.
Save-Remote "/sdcard/takirus/logs/motion.log" "motion.log"
Save-Remote "/sdcard/takirus/logs/motion.log.1" "motion.log.1"
Save-Remote "/sdcard/Android/data/$Package/files/takirus/logs/motion.log" "motion.log"
Save-Remote "/sdcard/Android/data/$Package/files/takirus/logs/motion.log.1" "motion.log.1"

# Internal files: reached through run-as, which requires a debuggable build.
Save-Remote "files/takirus.log" "takirus.log" -Internal
Save-Remote "files/takirus.log.0" "takirus.log.0" -Internal
Save-Remote "files/tdlib/tdlib.log" "tdlib.log" -Internal

# Current logcat buffer, filtered to our components and to TDLib auth errors.
$logcat = Join-Path $OutDir "logcat.txt"
if (Test-Path $logcat) { Remove-Item $logcat -Force }
& cmd /c "adb logcat -d -v time > `"$logcat`""
if (Test-Path $logcat) {
    Write-Host ("  {0,-24} {1,8:N0} bytes" -f "logcat.txt", (Get-Item $logcat).Length) -ForegroundColor Green
}

Write-Host ""
Write-Host "Most useful first:" -ForegroundColor Cyan
Write-Host "  ttelegram   ttm ...            auth steps, code type, errors with numeric codes"
Write-Host "  motion.log  ttm submitting ...  what was sent to Telegram"
Write-Host "  tdlib.log   Error : NNN : ...   server-side reason (API_ID_INVALID, FLOOD_WAIT, ...)"
