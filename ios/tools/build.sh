#!/bin/bash
# 서명 없이 앱을 빌드한다. Shared.framework 가 먼저 있어야 한다.
#   build.sh <Debug|Release> <iphoneos|iphonesimulator>
set -euo pipefail
cd "$(dirname "$0")/.."
[ "$2" = iphoneos ] && DEST='generic/platform=iOS' || DEST='generic/platform=iOS Simulator'
bash tools/quiet.sh xcode xcodebuild -project PhotoCoach.xcodeproj -scheme PhotoCoach -configuration "$1" \
  -destination "$DEST" -derivedDataPath build/xcode \
  ARCHS=arm64 ONLY_ACTIVE_ARCH=NO CODE_SIGNING_ALLOWED=NO \
  MARKETING_VERSION="${VERSION:-0.1.0}" CURRENT_PROJECT_VERSION="${GITHUB_RUN_NUMBER:-1}" build
