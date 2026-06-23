# Sky Rebound: Portable One-Click APK Build Script
# This script configures a fully portable JDK 17 and Android SDK if missing, and builds the APK.

$ErrorActionPreference = "Stop"
$ProjectDir = $PSScriptRoot

Write-Host "==============================================" -ForegroundColor Cyan
Write-Host "Starting build for Sky Rebound APK..." -ForegroundColor Cyan
Write-Host "==============================================" -ForegroundColor Cyan

$LocalJdkDir = Join-Path $ProjectDir ".gradle\local-jdk"
$LocalSdkDir = Join-Path $ProjectDir ".gradle\local-sdk"

# 1. Ensure JDK is available
$JavaHomePath = ""
$CommonJdkPaths = @(
    "$env:ProgramFiles\Android\Android Studio\jbr",
    "$env:ProgramFiles\Android\Android Studio\jre",
    "C:\Program Files\Android\Android Studio\jbr",
    "C:\Program Files\Android\Android Studio\jre"
)

foreach ($path in $CommonJdkPaths) {
    if (Test-Path "$path\bin\java.exe") {
        $JavaHomePath = $path
        break
    }
}

if ($JavaHomePath -eq "") {
    # Check for portable JDK
    if (Test-Path "$LocalJdkDir\bin\java.exe") {
        $JavaHomePath = $LocalJdkDir
    } else {
        # Check if java is already in PATH
        $javaCmd = Get-Command java.exe -ErrorAction SilentlyContinue
        if ($javaCmd) {
            Write-Host "Found java in PATH: $($javaCmd.Source)" -ForegroundColor Green
        } else {
            # Download Portable JDK 17
            Write-Host "JDK not found. Downloading portable JDK 17 (approx. 150MB)..." -ForegroundColor Yellow
            New-Item -ItemType Directory -Force -Path $LocalJdkDir | Out-Null
            $JdkZip = Join-Path $ProjectDir ".gradle\jdk.zip"
            $JdkUrl = "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/adoptium?project=jdk"
            
            [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
            (New-Object System.Net.WebClient).DownloadFile($JdkUrl, $JdkZip)
            
            Write-Host "Extracting JDK..." -ForegroundColor Yellow
            Expand-Archive -Path $JdkZip -DestinationPath "$LocalJdkDir-temp" -Force
            
            # Move contents out of the nested folder
            $nestedFolder = Get-ChildItem -Path "$LocalJdkDir-temp" -Directory | Select-Object -First 1
            Move-Item -Path "$($nestedFolder.FullName)\*" -Destination $LocalJdkDir -Force
            
            Remove-Item -Path $JdkZip -Force
            Remove-Item -Path "$LocalJdkDir-temp" -Recurse -Force
            $JavaHomePath = $LocalJdkDir
        }
    }
}

if ($JavaHomePath -ne "") {
    $env:JAVA_HOME = $JavaHomePath
    Write-Host "Using JAVA_HOME = $env:JAVA_HOME" -ForegroundColor Green
}

# 2. Ensure Android SDK is available
$AndroidSdkPath = ""
$CommonSdkPaths = @(
    "$env:LOCALAPPDATA\Android\Sdk",
    "C:\Users\$env:USERNAME\AppData\Local\Android\Sdk"
)

foreach ($path in $CommonSdkPaths) {
    if (Test-Path "$path\platform-tools") {
        $AndroidSdkPath = $path
        break
    }
}

if ($AndroidSdkPath -eq "") {
    # Check for portable SDK
    if (Test-Path "$LocalSdkDir\platform-tools") {
        $AndroidSdkPath = $LocalSdkDir
    } else {
        $SdkManager = Join-Path $LocalSdkDir "cmdline-tools\latest\bin\sdkmanager.bat"
        if (!(Test-Path $SdkManager)) {
            Write-Host "Android SDK not found. Downloading portable Android SDK cmdline-tools..." -ForegroundColor Yellow
            
            # Clean up old SDK dir to prevent Move-Item conflicts
            Remove-Item -Path $LocalSdkDir -Recurse -Force -ErrorAction SilentlyContinue
            
            New-Item -ItemType Directory -Force -Path $LocalSdkDir | Out-Null
            $SdkZip = Join-Path $ProjectDir ".gradle\sdk_tools.zip"
            $SdkUrl = "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
            
            [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
            (New-Object System.Net.WebClient).DownloadFile($SdkUrl, $SdkZip)
            
            Write-Host "Extracting SDK tools..." -ForegroundColor Yellow
            $TempSdkExtract = Join-Path $ProjectDir ".gradle\sdk-temp"
            Expand-Archive -Path $SdkZip -DestinationPath $TempSdkExtract -Force
            
            $LatestDir = Join-Path $LocalSdkDir "cmdline-tools\latest"
            New-Item -ItemType Directory -Force -Path $LatestDir | Out-Null
            Move-Item -Path "$TempSdkExtract\cmdline-tools\*" -Destination $LatestDir -Force
            
            Remove-Item -Path $SdkZip -Force
            Remove-Item -Path $TempSdkExtract -Recurse -Force
            
            $SdkManager = Join-Path $LatestDir "bin\sdkmanager.bat"
        } else {
            Write-Host "cmdline-tools already downloaded. Skipping download step." -ForegroundColor Green
        }
        
        # Install platform-tools, platforms;android-34, build-tools;34.0.0
        Write-Host "Installing platform-tools, platforms;android-34, build-tools;34.0.0..." -ForegroundColor Yellow
        
        # Auto-accept licenses via file pipe in cmd.exe
        $InputYFile = Join-Path $ProjectDir ".gradle\input_y.txt"
        New-Item -ItemType File -Path $InputYFile -Value "y`ny`ny`ny`ny`ny`n" -Force | Out-Null
        
        cmd /c "type `"$InputYFile`" | `"$SdkManager`" --sdk_root=`"$LocalSdkDir`" `"platform-tools`" `"platforms;android-34`" `"build-tools;34.0.0`""
        
        if (Test-Path "$LocalSdkDir\platform-tools") {
            $AndroidSdkPath = $LocalSdkDir
        } else {
            throw "Failed to install Android SDK components using sdkmanager."
        }
    }
}

if ($AndroidSdkPath -ne "") {
    Write-Host "Using Android SDK = $AndroidSdkPath" -ForegroundColor Green
    $LocalPropsFile = Join-Path $ProjectDir "local.properties"
    # Use forward slashes for sdk.dir to avoid properties escape issues
    $EscapedSdkPath = $AndroidSdkPath -replace '\\', '/'
    # Write using .NET to prevent UTF-8 BOM byte order marks in local.properties
    [System.IO.File]::WriteAllText($LocalPropsFile, "sdk.dir=$EscapedSdkPath`r`n")
    Write-Host "Successfully wrote local.properties." -ForegroundColor Green
}

# 3. Build APK
Write-Host "Building APK..." -ForegroundColor Cyan
try {
    & "$ProjectDir\gradlew.bat" assembleDebug
    
    $ApkPath = Join-Path $ProjectDir "app\build\outputs\apk\debug\app-debug.apk"
    if (Test-Path $ApkPath) {
        Write-Host "==============================================" -ForegroundColor Green
        Write-Host "BUILD SUCCESSFUL!" -ForegroundColor Green
        Write-Host "APK Location: $ApkPath" -ForegroundColor Green
        Write-Host "==============================================" -ForegroundColor Green
    } else {
        Write-Host "Build finished, but APK not found at expected location." -ForegroundColor Yellow
    }
} catch {
    Write-Host "==============================================" -ForegroundColor Red
    Write-Host "BUILD FAILED!" -ForegroundColor Red
    $err = $_.Exception.Message
    Write-Host "Error details: $err" -ForegroundColor Red
    Write-Host "==============================================" -ForegroundColor Red
}
