#!/bin/zsh
# Renders each mock screen to a 780 x 1688 PNG (390 x 844 at 2x) with headless Chrome.
# Usage: mocks/phone/render.sh <output folder>
set -e
cd "$(dirname "$0")"
out="${1:?Usage: render.sh <output folder>}"
mkdir -p "$out"
chrome="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
n=0
for id in home live courses course map shot green card summary stats bag; do
  n=$((n + 1))
  name=$(printf "%02d-%s" $n "$id")
  # Chrome won't make a window narrower than about 500 px, so render wider and crop to the phone.
  "$chrome" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=2 \
    --window-size=700,844 --screenshot="$out/$name.png" "file://$PWD/index.html?only=$id" >/dev/null 2>&1
  java Crop.java "$out/$name.png" 780 1688
done
echo "Rendered to $out"
