# Sky Rebound: Auto-Deploy and Run on Connected Device Script
# This script builds, installs, and launches the app on a connected device via adb.

$ErrorActionPreference = "Stop"
$ProjectDir = $PSScriptRoot

Write-Host "==============================================" -ForegroundColor Cyan
Write-Host "Starting Auto-Deploy for Sky Rebound..." -ForegroundColor Cyan
Write-Host "==============================================" -ForegroundColor Cyan

# 1. Locate adb.exe
$AdbPath = ""
$LocalSdkAdb = Join-Path $ProjectDir ".gradle\local-sdk\platform-tools\adb.exe"
$DefaultSdkAdb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"

if (Test-Path $LocalSdkAdb) {
    $AdbPath = $LocalSdkAdb
} elseif (Test-Path $DefaultSdkAdb) {
    $AdbPath = $DefaultSdkAdb
} else {
    $adbCmd = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($adbCmd) {
        $AdbPath = $adbCmd.Source
    }
}

if ($AdbPath -eq "") {
    Write-Host "ERROR: adb.exe not found in local SDK, default SDK, or PATH." -ForegroundColor Red
    Write-Host "Please build the project first using .\build_apk.ps1 to download SDK/platform-tools." -ForegroundColor Yellow
    exit 1
}

Write-Host "Using adb from: $AdbPath" -ForegroundColor Green

# 2. Check connected devices
Write-Host "Checking connected Android devices..." -ForegroundColor Cyan
$devicesOutput = & $AdbPath devices
Write-Host ($devicesOutput | Out-String)

# Parse devices
# Filter lines that have device, unauthorized, authorizing, offline, recovery
$devices = $devicesOutput | Where-Object { $_ -match '\s+(device|unauthorized|authorizing|offline|recovery)\b' }

# Handle array conversion if it's a single string
if ($devices -is [string]) {
    $devices = @($devices)
}

if ($devices.Count -eq 0 -or $devices -eq $null) {
    Write-Host "ERROR: No Android devices detected. Please connect your phone via USB and enable USB debugging." -ForegroundColor Red
    exit 1
}

# Split by whitespace to extract Device ID and State
$firstDevice = $devices[0] -split '\s+'
$deviceId = $firstDevice[0]
$deviceState = $firstDevice[1]

Write-Host "Device ID: $deviceId" -ForegroundColor Green
Write-Host "Device State: $deviceState" -ForegroundColor Green

if ($deviceState -ne "device") {
    if ($deviceState -eq "unauthorized" -or $deviceState -eq "authorizing") {
        Write-Host "==============================================" -ForegroundColor Red
        Write-Host "Device detected in [$deviceState] state!" -ForegroundColor Red
        Write-Host "Please check your phone's screen and click 'Allow USB Debugging'." -ForegroundColor Yellow
        Write-Host "Re-run this script after authorization." -ForegroundColor Yellow
        Write-Host "==============================================" -ForegroundColor Red
    } else {
        Write-Host "ERROR: Device is offline or in state: $deviceState." -ForegroundColor Red
    }
    exit 1
}

# 3. Build APK (calls build_apk.ps1)
Write-Host "Starting build process..." -ForegroundColor Cyan
& "$ProjectDir\build_apk.ps1"

$ApkPath = Join-Path $ProjectDir "app\build\outputs\apk\debug\app-debug.apk"
if (!(Test-Path $ApkPath)) {
    Write-Host "ERROR: APK not found after build!" -ForegroundColor Red
    exit 1
}

# 4. Install APK
Write-Host "Installing APK onto device ($deviceId)..." -ForegroundColor Cyan
$installResult = & $AdbPath -s $deviceId install -r $ApkPath
$installResultString = $installResult | Out-String
Write-Host $installResultString -ForegroundColor Green

if ($installResultString -notmatch "Success") {
    Write-Host "ERROR: Installation failed!" -ForegroundColor Red
    exit 1
}

# 5. Launch App
Write-Host "Launching Sky Rebound on device..." -ForegroundColor Cyan
$launchResult = & $AdbPath -s $deviceId shell monkey -p com.reboundgame.skyrebound -c android.intent.category.LAUNCHER 1
Write-Host $launchResult

# 6. Dump Logcat to verify launch
Write-Host "Dumping logcat (filtered by com.reboundgame.skyrebound) to verify launch..." -ForegroundColor Cyan
# Wait 2 seconds for app to initialize
Start-Sleep -Seconds 2
$logcatDump = & $AdbPath -s $deviceId logcat -d -t 100
$appLogs = $logcatDump | Where-Object { $_ -match "com.reboundgame.skyrebound|AndroidRuntime|ActivityManager" }
Write-Host "================== App Logs ==================" -ForegroundColor Yellow
$appLogs | Out-String | Write-Host
Write-Host "==============================================" -ForegroundColor Yellow

Write-Host "DEPLOYMENT COMPLETE!" -ForegroundColor Green
