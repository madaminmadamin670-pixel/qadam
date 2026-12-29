#!/bin/sh
# Runs xcodebuild for the app and shows only what went wrong. The whole story is kept in build/logs.
# Usage: sh iosApp/xcode.sh <name of the log> <arguments of xcodebuild>
name=$1
shift
log=build/logs/$name.log
mkdir -p build/logs
if xcodebuild -project iosApp/Qadam.xcodeproj -scheme Qadam -derivedDataPath build/xcode "$@" >"$log" 2>&1; then
  grep -E "\.swift:[0-9]+:[0-9]+: warning:" "$log" | sort -u || true
else
  grep -nE "error:|^e: |What went wrong|FAILED|Undefined symbol|ld: " -A4 "$log" | head -120
  exit 1
fi
