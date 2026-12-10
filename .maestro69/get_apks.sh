#!/usr/bin/env bash
# Downloads the newest APK of every app in apps.txt (prefers x86_64, then universal, then arm64).
set -u
mkdir -p apks out69
grep -v '^#' .maestro69/apps.txt | while IFS='|' read -r name repo kind; do
  name=$(echo "$name" | xargs); repo=$(echo "$repo" | xargs)
  [ -z "$name" ] && continue
  pat=""
  if [[ "$repo" == artifact:* ]]; then
    # artifact:OWNER/REPO = the APK from that repo's newest successful build (Actions artifact)
    arepo="${repo#artifact:}"; apat=""
    # artifact:OWNER/REPO#PATTERN = pick the APK whose name contains PATTERN
    if [[ "$arepo" == *"#"* ]]; then apat="${arepo#*#}"; arepo="${arepo%%#*}"; fi
    run=$(gh api "repos/$arepo/actions/runs?status=success&per_page=20" --jq '[.workflow_runs[] | select(.name|startswith("Build 69"))][0].id' 2>/dev/null)
    aid=$(gh api "repos/$arepo/actions/runs/$run/artifacts" --jq '.artifacts[0].id' 2>/dev/null)
    rm -rf /tmp/art && mkdir -p /tmp/art
    if [ -n "$aid" ] && gh api "repos/$arepo/actions/artifacts/$aid/zip" > /tmp/art/a.zip 2>/tmp/art/err && unzip -qo /tmp/art/a.zip -d /tmp/art; then
      f=$(find /tmp/art -name "*${apat}*.apk" | head -1)
      [ -n "$f" ] && cp "$f" "apks/$name.apk" && echo "$name: run $run $(basename "$f")" | tee -a out69/apps-found.txt
    else
      echo "$name: artifact download failed (run $run): $(head -c 300 /tmp/art/err)" | tee -a out69/apps-found.txt
    fi
    continue
  fi
  if [ "$repo" = "self" ]; then repo="$GITHUB_REPOSITORY"; rel="tags/mod69-latest"
  elif [[ "$repo" == self@* ]]; then
    # self@TAG#PATTERN = an APK attached to this repo's release TAG whose name contains PATTERN
    spec="${repo#self@}"; rel="tags/${spec%%#*}"; pat="${spec#*#}"; repo="$GITHUB_REPOSITORY"
  else rel=""; fi
  if [ -n "$rel" ]; then
    json=$(gh api "repos/$repo/releases/$rel" 2>/dev/null)
  else
    json=$(gh api "repos/$repo/releases?per_page=10" --jq '[.[] | select(any(.assets[]; .name|endswith(".apk")))][0]' 2>/dev/null)
  fi
  if [ -n "$pat" ]; then
    url=$(echo "$json" | jq -r --arg p "$pat" '[.assets[] | select(.name|contains($p))][0].browser_download_url // empty')
    tag=$(echo "$json" | jq -r '.tag_name // "?"')
    if [ -z "$url" ]; then echo "$name: no APK found" | tee -a out69/apps-found.txt; continue; fi
    curl -sSL -o "apks/$name.apk" "$url" && echo "$name: $tag $(basename "$url")" | tee -a out69/apps-found.txt
    continue
  fi
  url=$(echo "$json" | jq -r '
    [.assets[] | select(.name|endswith(".apk"))] as $a |
    ( [$a[] | select(.name|test("x86_64";"i"))] + [$a[] | select(.name|test("universal";"i"))]
      + [$a[] | select(.name|test("arm64";"i"))] + $a ) | .[0].browser_download_url // empty')
  tag=$(echo "$json" | jq -r '.tag_name // "?"')
  if [ -z "$url" ]; then echo "$name: no APK found" | tee -a out69/apps-found.txt; continue; fi
  curl -sSL -o "apks/$name.apk" "$url" && echo "$name: $tag $(basename "$url")" | tee -a out69/apps-found.txt
done

# 20 ongoing MangaDex titles + the MangaDex extension
python3 .maestro69/make_seed.py | tee out69/seed.txt
