@echo off
setlocal
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle 8.13 is required. Android Studio is optional; use GitHub Actions if Gradle is not installed.
  exit /b 1
)
gradle --no-daemon testDebugUnitTest assembleDebug
if not "%APK_LIMIT_KEYSTORE_PATH%"=="" gradle --no-daemon assembleRelease
echo Build output: app\build\outputs\apk\
endlocal
