@echo off
REM AutoCheckin App Installation Script
REM Make sure your Android device is connected via USB with ADB enabled

setlocal enabledelayedexpansion

REM Try to find adb in common locations
set "adb_found=0"
set "adb_path="

if exist "%ANDROID_HOME%\platform-tools\adb.exe" (
    set "adb_path=%ANDROID_HOME%\platform-tools\adb.exe"
    set "adb_found=1"
) else if exist "C:\Android\sdk\platform-tools\adb.exe" (
    set "adb_path=C:\Android\sdk\platform-tools\adb.exe"
    set "adb_found=1"
) else if exist "%LOCALAPPDATA%\Android\sdk\platform-tools\adb.exe" (
    set "adb_path=%LOCALAPPDATA%\Android\sdk\platform-tools\adb.exe"
    set "adb_found=1"
) else (
    for /f "delims=" %%i in ('where adb 2^>nul') do (
        set "adb_path=%%i"
        set "adb_found=1"
    )
)

if !adb_found! equ 0 (
    echo Error: adb not found. Please set ANDROID_HOME or add adb to your PATH.
    pause
    exit /b 1
)

echo Found adb at: !adb_path!
echo.

REM Get the app directory
set "app_dir=%~dp0"
set "apk_path=%app_dir%app\build\outputs\apk\debug\app-debug.apk"

if not exist "!apk_path!" (
    echo Error: APK not found at !apk_path!
    echo Please run: gradlew assembleDebug
    pause
    exit /b 1
)

echo Installing APK: !apk_path!
echo.

REM Install the app
"!adb_path!" install -r "!apk_path!"

if errorlevel 1 (
    echo.
    echo Installation failed. Make sure your device is connected and USB debugging is enabled.
    pause
    exit /b 1
) else (
    echo.
    echo Installation successful!
    echo Launching app...
    "!adb_path!" shell am start -n "com.personal.autocheckin/.MainActivity"
    echo.
    echo App launched!
)

pause
