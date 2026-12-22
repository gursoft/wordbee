#!/usr/bin/env bash
# Android APK (ve Play Store için AAB) üretir.
# Çıktılar:
#   composeApp/build/outputs/apk/release/composeApp-release.apk
#   composeApp/build/outputs/bundle/release/composeApp-release.aab
set -euo pipefail
cd "$(dirname "$0")/.."
chmod +x gradlew
./gradlew :composeApp:assembleRelease :composeApp:bundleRelease
mkdir -p dist
cp composeApp/build/outputs/apk/release/composeApp-release.apk dist/WordBee.apk
cp composeApp/build/outputs/bundle/release/composeApp-release.aab dist/WordBee.aab
echo "Hazır: dist/WordBee.apk ve dist/WordBee.aab"
