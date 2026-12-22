#!/usr/bin/env bash
# iOS IPA üretir (yalnızca macOS + Xcode).
# Kullanım:
#   TEAM_ID=ABCDE12345 ./scripts/build-ipa.sh                 # App Store Connect / TestFlight
#   TEAM_ID=ABCDE12345 METHOD=release-testing ./scripts/build-ipa.sh   # Ad Hoc (kayıtlı cihazlar)
#   TEAM_ID=ABCDE12345 METHOD=debugging ./scripts/build-ipa.sh         # Development
set -euo pipefail
cd "$(dirname "$0")/.."
: "${TEAM_ID:?TEAM_ID ortam değişkenini Apple Developer takım kimliğinizle verin}"
METHOD="${METHOD:-app-store-connect}"

command -v xcodegen >/dev/null || brew install xcodegen
(cd iosApp && xcodegen && pod install)

mkdir -p build
cat > build/ExportOptions.plist <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key><string>${METHOD}</string>
  <key>teamID</key><string>${TEAM_ID}</string>
  <key>signingStyle</key><string>automatic</string>
  <key>uploadSymbols</key><true/>
</dict>
</plist>
PLIST

xcodebuild -workspace iosApp/iosApp.xcworkspace -scheme iosApp -configuration Release \
  -destination 'generic/platform=iOS' -archivePath build/WordBee.xcarchive \
  DEVELOPMENT_TEAM="$TEAM_ID" -allowProvisioningUpdates archive

xcodebuild -exportArchive -archivePath build/WordBee.xcarchive \
  -exportPath build/ipa -exportOptionsPlist build/ExportOptions.plist -allowProvisioningUpdates

mkdir -p dist
cp build/ipa/*.ipa dist/WordBee.ipa
echo "Hazır: dist/WordBee.ipa"
