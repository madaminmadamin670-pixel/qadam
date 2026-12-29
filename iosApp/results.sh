#!/bin/sh
# Puts a folder with what the build has made into a branch of the same name, which holds only the newest results.
# Usage: sh iosApp/results.sh <folder>
set -e
out=$1
mkdir -p "$out/logs"
cp build/logs/tests.log "$out/logs/" 2>/dev/null || true
for log in build/logs/simulator.log build/logs/iphone.log; do
  [ -f "$log" ] || continue
  gzip -c "$log" > "$out/logs/$(basename "$log").gz"
  grep -nE "error:|^e: |What went wrong|FAILED|Undefined symbol|ld: " -A4 "$log" | head -200 > "$out/logs/$(basename "$log" .log)-errors.txt" || true
done
echo "$STATE $GITHUB_SHA $(date -u +%Y-%m-%dT%H:%MZ)" > "$out/holat.txt"

cd "$out"
git init -q -b "$out"
git add -A -f .
git -c user.name=github-actions -c user.email=41898282+github-actions[bot]@users.noreply.github.com -c commit.gpgsign=false commit -qm "$STATE"
git push -qf "https://x-access-token:$TOKEN@github.com/$GITHUB_REPOSITORY.git" "$out"
