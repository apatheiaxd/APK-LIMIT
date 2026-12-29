#!/usr/bin/env bash
set -euo pipefail

if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle 8.13 is required. Android Studio is optional; use GitHub Actions if Gradle is not installed." >&2
  exit 1
fi

gradle --no-daemon testDebugUnitTest assembleDebug
if [[ -n "${APK_LIMIT_KEYSTORE_PATH:-}" ]]; then
  gradle --no-daemon assembleRelease
else
  echo "Skipping signed release: set APK_LIMIT_KEYSTORE_PATH and signing environment variables."
fi

echo "Build output: app/build/outputs/apk/"
