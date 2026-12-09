# AutoCheckin App Installation Script (PowerShell)
# Make sure your Android device is connected via USB with ADB enabled

# Find adb
$adb_path = $null

# Try common locations
$common_paths = @(
    "$env:ANDROID_HOME\platform-tools\adb.exe",
    "C:\Android\sdk\platform-tools\adb.exe",
    "$env:LOCALAPPDATA\Android\sdk\platform-tools\adb.exe"
)

foreach ($path in $common_paths) {
    if (Test-Path $path) {
        $adb_path = $path
        break
    }
}

# Try using 'where' command if not found
if (-not $adb_path) {
    try {
        $adb_path = (Get-Command adb -ErrorAction Stop).Source
    } catch {
        Write-Host "Error: adb not found. Please set ANDROID_HOME or add adb to your PATH." -ForegroundColor Red
        Read-Host "Press Enter to exit"
        exit 1
    }
}

Write-Host "Found adb at: $adb_path" -ForegroundColor Green
Write-Host ""

# Get the APK path
$script_dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$apk_path = "$script_dir\app\build\outputs\apk\debug\app-debug.apk"

if (-not (Test-Path $apk_path)) {
    Write-Host "Error: APK not found at $apk_path" -ForegroundColor Red
    Write-Host "Please run: gradlew assembleDebug" -ForegroundColor Yellow
    Read-Host "Press Enter to exit"
    exit 1
}

Write-Host "Installing APK: $apk_path" -ForegroundColor Cyan
Write-Host ""

# Install the app
& $adb_path install -r $apk_path

if ($LASTEXITCODE -ne 0) {
    Write-Host ""
    Write-Host "Installation failed. Make sure your device is connected and USB debugging is enabled." -ForegroundColor Red
    Read-Host "Press Enter to exit"
    exit 1
} else {
    Write-Host ""
    Write-Host "Installation successful!" -ForegroundColor Green
    Write-Host "Launching app..." -ForegroundColor Cyan

    & $adb_path shell am start -n "com.personal.autocheckin/.MainActivity"

    Write-Host ""
    Write-Host "App launched!" -ForegroundColor Green
}

Read-Host "Press Enter to exit"
