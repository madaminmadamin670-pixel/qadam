#!/bin/sh
# Puts what the build has made into the branch "natija", which holds only the newest results.
set -e
mkdir -p natija/logs
cp build/logs/tests.log natija/logs/ 2>/dev/null || true
for log in build/logs/simulator.log build/logs/iphone.log; do
  [ -f "$log" ] || continue
  gzip -c "$log" > "natija/logs/$(basename "$log").gz"
  grep -nE "error:|^e: |What went wrong|FAILED|Undefined symbol|ld: " -A4 "$log" | head -200 > "natija/logs/$(basename "$log" .log)-errors.txt" || true
done
echo "$STATE $GITHUB_SHA $(date -u +%Y-%m-%dT%H:%MZ)" > natija/holat.txt

cd natija
git init -q -b natija
git add -A -f .
git -c user.name=github-actions -c user.email=41898282+github-actions[bot]@users.noreply.github.com -c commit.gpgsign=false commit -qm "$STATE"
git push -qf "https://x-access-token:$TOKEN@github.com/$GITHUB_REPOSITORY.git" natija
