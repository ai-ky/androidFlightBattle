@echo off
set DIRNAME=%~dp0
if "%DIRNAME%" == "" set DIRNAME=.

if not exist "%DIRNAME%gradle\wrapper\gradle-wrapper.jar" (
    echo Downloading gradle-wrapper.jar...
    mkdir "%DIRNAME%gradle\wrapper" 2>nul
    powershell -Command "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; (New-Object System.Net.WebClient).DownloadFile('https://raw.githubusercontent.com/gradle/gradle/v8.5.0/gradle/wrapper/gradle-wrapper.jar', '%DIRNAME%gradle\wrapper\gradle-wrapper.jar')"
)

if not defined JAVA_HOME (
    set JAVA_EXE=java.exe
) else (
    set JAVA_EXE="%JAVA_HOME%\bin\java.exe"
)

%JAVA_EXE% -version >nul 2>&1
if "%ERRORLEVEL%" == "0" (
    %JAVA_EXE% "-XX:MaxMetaspaceSize=256m" -classpath "%DIRNAME%gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
) else (
    echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
    exit /b 1
)
