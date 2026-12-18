#!/usr/bin/env bash
# Installs Moto Desktop on the connected Android device.
# Usage: ./scripts/install.sh [apk_path]
#   Without a path it uses app/build/outputs/apk/debug/app-debug.apk if it
#   exists, otherwise the latest CI artifact (requires gh).
set -euo pipefail

PACKAGE="io.github.tajeswar27544.motodesktop"
REPO="Tajeswar27544/moto-desktop-launcher"
ARTIFACT="moto-desktop-launcher-debug"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"

command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }
adb get-state </dev/null >/dev/null 2>&1 || { echo "No Android device connected (adb)" >&2; exit 1; }

APK="${1:-}"
if [[ -z "$APK" ]]; then
    if [[ -f "$ROOT/app/build/outputs/apk/debug/app-debug.apk" ]]; then
        APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
    elif command -v gh >/dev/null; then
        TMP="$(mktemp -d)"
        trap 'rm -rf "$TMP"' EXIT
        echo "Downloading the latest CI build..."
        gh run download -R "$REPO" -n "$ARTIFACT" -D "$TMP"
        APK="$TMP/app-debug.apk"
    else
        echo "No APK: build one (gradle assembleDebug), pass one, or install gh" >&2
        exit 1
    fi
fi
[[ -f "$APK" ]] || { echo "APK not found: $APK" >&2; exit 1; }

# CI debug builds are signed with a fresh key each run, so an update may fail.
if ! adb install -r "$APK" </dev/null; then
    echo "Update failed (fresh CI signing key?), uninstalling first..."
    adb uninstall "$PACKAGE" </dev/null >/dev/null 2>&1 || true
    adb install "$APK" </dev/null
fi

adb shell appops set "$PACKAGE" SYSTEM_ALERT_WINDOW allow </dev/null
adb shell appops set "$PACKAGE" GET_USAGE_STATS allow </dev/null

echo "Installed $PACKAGE. Start it with: ./scripts/start-desktop.sh"
