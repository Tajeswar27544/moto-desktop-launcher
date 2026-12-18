#!/usr/bin/env bash
# Starts Moto Desktop on a display of the connected Android device.
# Usage: ./start-desktop.sh [display_id]
#        Without an id, the newest scrcpy virtual display is used.
set -euo pipefail

PACKAGE="io.github.tajeswar27544.motodesktop"

command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }

DISPLAY_ID="${1:-}"
if [[ -z "$DISPLAY_ID" ]]; then
    DISPLAY_ID=$(adb shell dumpsys display 2>/dev/null |
        sed -n 's/.*DisplayInfo{"scrcpy", displayId \([0-9]*\).*/\1/p' |
        sort -un | tail -n 1)
fi

if [[ -z "$DISPLAY_ID" ]]; then
    echo "No scrcpy display found. Available displays:" >&2
    adb shell dumpsys display 2>/dev/null |
        sed -n 's/.*DisplayInfo{"\([^"]*\)", displayId \([0-9]*\).*/  id \2: \1/p' |
        sort -u | head -n 10 >&2
    echo "Pass one explicitly: $0 <display_id>" >&2
    exit 1
fi

echo "Starting Moto Desktop on display $DISPLAY_ID"
adb shell am start --display "$DISPLAY_ID" -n "$PACKAGE/.HomeActivity"
