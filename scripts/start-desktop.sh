#!/usr/bin/env bash
# Starts the Moto desktop session on the connected Android device.
# Usage: ./start-desktop.sh [display_id]
#   Explicit id, else the newest scrcpy display, else any secondary display.
#   If there is no display at all, a new scrcpy display is started and this
#   script keeps it alive (so run it in a terminal).
set -euo pipefail

PACKAGE="io.github.tajeswar27544.motodesktop"
RESOLUTION="${MOTO_RESOLUTION:-1920x1080}"
DENSITY="${MOTO_DENSITY:-240}"
BITRATE="${MOTO_BITRATE:-30M}"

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

SCRCPY_PID=""
if [[ -z "$DISPLAY_ID" ]]; then
    command -v scrcpy >/dev/null || {
        echo "No display found and scrcpy is not installed" >&2
        exit 1
    }
    EXISTING=" $(displays | awk '$2 == "scrcpy" { print $1 }' | tr '\n' ' ') "
    echo "No desktop display running - starting scrcpy ${RESOLUTION}/${DENSITY}..."
    scrcpy --new-display="${RESOLUTION}/${DENSITY}" --video-bit-rate="${BITRATE}" --keep-active &
    SCRCPY_PID=$!
    trap 'kill "$SCRCPY_PID" 2>/dev/null || true' EXIT INT TERM

    for _ in {1..30}; do
        for id in $(displays | awk '$2 == "scrcpy" { print $1 }'); do
            if [[ "$EXISTING" != *" $id "* ]]; then
                DISPLAY_ID="$id"
            fi
        done
        if [[ -n "$DISPLAY_ID" ]]; then
            break
        fi
        sleep 1
    done
    if [[ -z "$DISPLAY_ID" ]]; then
        echo "Could not find the scrcpy display" >&2
        exit 1
    fi
fi

echo "Starting Moto Desktop on display $DISPLAY_ID"
adb shell am start --display "$DISPLAY_ID" -n "$PACKAGE/.HomeActivity" </dev/null
# The system also starts its own home on a new display; re-assert ours.
sleep 2
adb shell am start --display "$DISPLAY_ID" -n "$PACKAGE/.HomeActivity" </dev/null

if [[ -n "$SCRCPY_PID" ]]; then
    wait "$SCRCPY_PID"
fi
