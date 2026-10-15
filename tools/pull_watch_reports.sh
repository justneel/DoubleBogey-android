#!/bin/bash
# Pulls the reports from Settings > Debug builds > Screenshot the watch off the phone into watch-reports/ (git-ignored),
# and prints each report's note. Each report folder holds screenshot.png, report.json (everything the watch knew), course.json,
# debug-log.txt, phone-state.json, phone-debug-log.txt, images/, and report-meta.json (the note, and "handled").
#
#   tools/pull_watch_reports.sh [-s <phone serial>] [--clear]
#
# --clear deletes the reports from the phone once they are on this computer. A report folder you already pulled is overwritten,
# so a "handled": true you set in report-meta.json here is lost if you pull it again before clearing the phone.
set -euo pipefail
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
SERIAL=()
CLEAR=0
while [ $# -gt 0 ]; do
  case "$1" in
    -s) SERIAL=(-s "$2"); shift 2 ;;
    --clear) CLEAR=1; shift ;;
    *) echo "unknown option $1" >&2; exit 2 ;;
  esac
done
APP=com.justneel.golfrangefinder
DEST="$(cd "$(dirname "$0")/.." && pwd)/watch-reports"
mkdir -p "$DEST"
"$ADB" ${SERIAL[@]+"${SERIAL[@]}"} exec-out run-as "$APP" tar -c -C files watch-reports | tar -x -C "$DEST" --strip-components=1
python3 - "$DEST" <<'PY'
import json, os, sys, datetime
dest = sys.argv[1]
rows = []
for name in sorted(os.listdir(dest)):
    meta = os.path.join(dest, name, "report-meta.json")
    if os.path.isfile(meta):
        m = json.load(open(meta))
        rows.append((m.get("takenAtMs", 0), name, m))
for taken, name, m in sorted(rows):
    when = datetime.datetime.fromtimestamp(taken / 1000).strftime("%Y-%m-%d %H:%M:%S")
    state = "handled" if m.get("handled") else "NEW"
    print(f"[{state}] {name}  {when}  screenshot={'yes' if m.get('hasScreenshot') else 'no'}")
    print("    " + (m.get("note") or "(no note)").replace("\n", "\n    "))
PY
if [ "$CLEAR" = 1 ]; then
  "$ADB" ${SERIAL[@]+"${SERIAL[@]}"} shell run-as "$APP" rm -rf files/watch-reports
  echo "Cleared the reports from the phone."
fi
