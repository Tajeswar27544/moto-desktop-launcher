#!/usr/bin/env bash
# Starts Moto Desktop on a display of the connected Android device.
# Usage: ./start-desktop.sh [display_id]
#        Without an id: the newest scrcpy virtual display, else the newest
#        secondary display, else the default display.
set -euo pipefail

PACKAGE="io.github.tajeswar27544.motodesktop"

command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }
adb get-state </dev/null >/dev/null 2>&1 || { echo "No Android device connected (adb)" >&2; exit 1; }

# "display_id name" for every display on the device.
displays() {
    adb shell dumpsys display </dev/null 2>/dev/null |
        sed -n 's/.*DisplayInfo{"\([^"]*\)", displayId \([0-9]*\).*/\2 \1/p' |
        sort -un
}

DISPLAY_ID="${1:-}"
if [[ -z "$DISPLAY_ID" ]]; then
    DISPLAY_ID=$(displays | awk '$2 == "scrcpy" { print $1 }' | tail -n 1)
fi
if [[ -z "$DISPLAY_ID" ]]; then
    DISPLAY_ID=$(displays | awk '$1 != 0 { print $1 }' | tail -n 1)
fi
if [[ -z "$DISPLAY_ID" ]]; then
    echo "No secondary display found - open a desktop display first (e.g. scrcpy)," >&2
    echo "or pass a display id explicitly." >&2
    displays >&2
    exit 1
fi

echo "Starting Moto Desktop on display $DISPLAY_ID"
adb shell am start --display "$DISPLAY_ID" -n "$PACKAGE/.HomeActivity" </dev/null
