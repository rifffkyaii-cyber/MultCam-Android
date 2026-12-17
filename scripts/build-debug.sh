#!/usr/bin/env bash
set -euo pipefail

if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle belum terpasang. Buka proyek ini di Android Studio atau pasang Gradle terlebih dahulu."
  exit 1
fi

gradle --no-daemon assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk app/build/outputs/apk/debug/MultCam-v1.1-debug.apk
printf '\nAPK siap: app/build/outputs/apk/debug/MultCam-v1.1-debug.apk\n'
