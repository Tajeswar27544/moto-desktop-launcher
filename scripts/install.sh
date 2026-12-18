#!/usr/bin/env bash
# Installs Moto Desktop: the APK on the connected Android device, the session
# script and a Linux application entry, then starts the session in a new shell.
# Usage: ./scripts/install.sh [--no-start] [apk_path]
#   Without a path it uses app/build/outputs/apk/debug/app-debug.apk if it
#   exists, otherwise the latest CI artifact (requires gh).
#   --no-start only sets things up, without opening the desktop session.
# Re-run it to update everything.
set -euo pipefail

PACKAGE="io.github.tajeswar27544.motodesktop"
REPO="Tajeswar27544/moto-desktop-launcher"
ARTIFACT="moto-desktop-launcher-debug"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RAW_BASE="https://raw.githubusercontent.com/$REPO/main"

BIN_DIR="$HOME/.local/bin"
APP_DIR="$HOME/.local/share/applications"
SESSION="$BIN_DIR/moto-desktop-session"
DESKTOP_FILE="$APP_DIR/moto-desktop-launcher.desktop"

NO_START=0
if [[ "${1:-}" == "--no-start" ]]; then
    NO_START=1
    shift
fi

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

# Session script (kept in sync with the repo).
mkdir -p "$BIN_DIR" "$APP_DIR"
if [[ -f "$ROOT/scripts/start-desktop.sh" ]]; then
    cp "$ROOT/scripts/start-desktop.sh" "$SESSION"
else
    curl -fsSL "$RAW_BASE/scripts/start-desktop.sh" -o "$SESSION"
fi
chmod 755 "$SESSION"

# Linux application entry.
if command -v xdg-terminal-exec >/dev/null; then
    EXEC_LINE="xdg-terminal-exec $SESSION"
    TERMINAL_LINE="Terminal=false"
else
    EXEC_LINE="$SESSION"
    TERMINAL_LINE="Terminal=true"
fi
cat > "$DESKTOP_FILE" <<EOF
[Desktop Entry]
Version=1.0
Type=Application
Name=Moto Desktop
Comment=Android desktop mode over scrcpy
Exec=$EXEC_LINE
Icon=computer
$TERMINAL_LINE
Categories=Utility;
StartupNotify=false
EOF

if command -v update-desktop-database >/dev/null; then
    update-desktop-database "$APP_DIR" >/dev/null 2>&1 || true
fi

echo "Installed:"
echo "  $PACKAGE (APK on the device)"
echo "  $SESSION"
echo "  $DESKTOP_FILE"

# Start the whole session in a new shell.
if [[ "$NO_START" -eq 0 ]]; then
    echo "Starting the desktop session..."
    if command -v xdg-terminal-exec >/dev/null; then
        setsid -f xdg-terminal-exec "$SESSION" >/dev/null 2>&1 || true
    else
        setsid -f "$SESSION" >/dev/null 2>&1 || true
    fi
fi
