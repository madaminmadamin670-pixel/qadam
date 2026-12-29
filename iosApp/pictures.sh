#!/bin/sh
# Opens every page of the app on a simulator and takes a picture of it.
# Usage: PHONE="iPhone 17" sh iosApp/pictures.sh <Qadam.app> <folder for the pictures>
set -e
app=$1
out=$2
id=uz.qadam.app

# Several versions of iOS may have a phone of this name. The newest one is taken.
phone=$(xcrun simctl list devices available -j | python3 -c '
import json, sys
print(max((version, one["udid"]) for version, all in json.load(sys.stdin)["devices"].items() for one in all if one["name"] == sys.argv[1])[1])
' "${PHONE:-iPhone 17}")

mkdir -p "$out"
xcrun simctl boot "$phone" 2>/dev/null || true
xcrun simctl bootstatus "$phone" -b >/dev/null
xcrun simctl status_bar "$phone" override --time 9:41 --batteryState charged --batteryLevel 100 --wifiBars 3 --cellularBars 4

picture() { # name, language, and what else the app is started with
  name=$1
  lang=$2
  shift 2
  xcrun simctl launch --terminate-running-process "$phone" $id "$@" -AppleLanguages "($lang)" >/dev/null
  sleep $pause
  xcrun simctl io "$phone" screenshot "$out/$name.png" >/dev/null 2>&1
}

xcrun simctl uninstall "$phone" $id 2>/dev/null || true
xcrun simctl install "$phone" "$app"
# The first start takes longest.
pause=30
picture first uz
pause=10
for page in today stats awards profile; do picture "uz-$page" uz -demo $page; done
xcrun simctl ui "$phone" appearance dark
for page in today stats; do picture "ru-dark-$page" ru -demo $page; done
xcrun simctl ui "$phone" appearance light
# Last, because the walk goes on from then on.
picture uz-walk uz -demo walk

# What the app has said in the meantime. Nothing here means that nothing went wrong.
xcrun simctl spawn "$phone" log show --last 5m --style compact \
  --predicate 'process == "Qadam" AND (eventMessage CONTAINS "Qadam:" OR messageType == fault)' > "$out/log.txt" 2>/dev/null || true
ls "$out"
