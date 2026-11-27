@echo off
chcp 65001 >nul
REM ============================================================
REM  本地一键编译脚本（需要本机已安装 JDK 17 + Android SDK + Gradle）
REM  若本机没环境，请用 .github/workflows/build-apk.yml 走 GitHub 云编译
REM ============================================================

setlocal

echo [1/4] 检查 Java...
where java >nul 2>nul
if errorlevel 1 (
  echo [ERROR] 未找到 java，请先安装 JDK 17 并配置 JAVA_HOME / Path。
  goto :fail
)
java -version

echo [2/4] 检查 Gradle...
where gradle >nul 2>nul
if errorlevel 1 (
  echo [INFO] 未找到全局 gradle，将使用 wrapper（需已存在 gradlew.bat）。
) else (
  gradle --version
)

echo [3/4] 检查 Android SDK...
if "%ANDROID_HOME%"=="" (
  if "%ANDROID_SDK_ROOT%"=="" (
    echo [ERROR] 未设置 ANDROID_HOME / ANDROID_SDK_ROOT。
    goto :fail
  )
)

echo [4/4] 开始编译 Debug APK...
if exist "%~dp0gradlew.bat" (
  call "%~dp0gradlew.bat" -p "%~dp0" assembleDebug --no-daemon
) else (
  gradle -p "%~dp0" wrapper --gradle-version 8.7
  call "%~dp0gradlew.bat" -p "%~dp0" assembleDebug --no-daemon
)

if errorlevel 1 goto :fail

echo.
echo [SUCCESS] 编译完成！APK 位置：
echo   %~dp0app\build\outputs\apk\debug\app-debug.apk
echo.
goto :end

:fail
echo.
echo [FAILED] 编译失败，请按上方提示配置环境。
exit /b 1

:end
endlocal
