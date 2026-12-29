@echo off
setlocal
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle 8.13 is required. Open this project in Android Studio.
  exit /b 1
)
gradle --no-daemon assembleDebug
if not "%APK_LIMIT_KEYSTORE_PATH%"=="" gradle --no-daemon assembleRelease
echo Build output: app\build\outputs\apk\
endlocal
