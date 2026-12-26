#!/usr/bin/env bash
# Moto Desktop Launcher installer
#
# Sets up the Moto Desktop Launcher (Android launcher for desktop mode over
# scrcpy) for the current user:
#   - installs the APK on the connected Android device
#   - ~/.local/bin/moto-desktop-launcher   (starts the desktop session)
#   - ~/.local/share/applications/moto-desktop-launcher.desktop
#
# Requires: adb to install/run (and scrcpy to start a display). The APK is
# taken from a local build, a given path, or the latest CI artifact (gh).
#
# Usage: ./moto-desktop-launcher-install.sh [install|uninstall] [apk_path]
#        curl -fsSL https://raw.githubusercontent.com/Tajeswar27544/moto-desktop-launcher/main/moto-desktop-launcher-install.sh | bash

set -euo pipefail

if [[ ${EUID:-$(id -u)} -eq 0 ]]; then
    echo "error: run as your desktop user, not root (it installs into \$HOME)" >&2
    exit 1
fi

PACKAGE="io.github.tajeswar27544.motodesktop"
REPO="Tajeswar27544/moto-desktop-launcher"
ARTIFACT="moto-desktop-launcher-debug"
RAW_BASE="https://raw.githubusercontent.com/$REPO/main"

BIN_DIR="$HOME/.local/bin"
APP_DIR="$HOME/.local/share/applications"
DESKTOP_FILE="$APP_DIR/moto-desktop-launcher.desktop"
LAUNCHER_BIN="$BIN_DIR/moto-desktop-launcher"
SESSION_BIN="$BIN_DIR/moto-desktop-session"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

usage() {
    echo "usage: $0 [install|uninstall] [apk_path]" >&2
}

need_adb_device() {
    command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }
    adb get-state </dev/null >/dev/null 2>&1 || { echo "No Android device connected (adb)" >&2; exit 1; }
}

install_apk() {
    local apk="${1:-}"
    need_adb_device

    if [[ -z "$apk" ]]; then
        local local_apk=""
        local script_path="${BASH_SOURCE[0]:-}"
        if [[ -n "$script_path" && -f "$script_path" ]]; then
            local_apk="$(cd "$(dirname "$script_path")" && pwd)/app/build/outputs/apk/debug/app-debug.apk"
        fi
        if [[ -n "$local_apk" && -f "$local_apk" ]]; then
            apk="$local_apk"
        elif command -v gh >/dev/null; then
            echo "Downloading the latest CI build..."
            gh run download -R "$REPO" -n "$ARTIFACT" -D "$TMP_DIR"
            apk="$TMP_DIR/app-debug.apk"
        else
            echo "No APK: build one (gradle assembleDebug), pass an APK path, or install gh" >&2
            exit 1
        fi
    fi
    [[ -f "$apk" ]] || { echo "APK not found: $apk" >&2; exit 1; }

    # CI debug builds are signed with a fresh key each run, so an update may fail.
    if ! adb install -r "$apk" </dev/null; then
        echo "Update failed (fresh CI signing key?), uninstalling first..."
        adb uninstall "$PACKAGE" </dev/null >/dev/null 2>&1 || true
        adb install "$apk" </dev/null
    fi

    adb shell appops set "$PACKAGE" SYSTEM_ALERT_WINDOW allow </dev/null
    adb shell appops set "$PACKAGE" GET_USAGE_STATS allow </dev/null
}

uninstall() {
    rm -f "$LAUNCHER_BIN" "$SESSION_BIN" "$DESKTOP_FILE"
    if command -v update-desktop-database >/dev/null; then
        update-desktop-database "$APP_DIR" >/dev/null 2>&1 || true
    fi

    if command -v adb >/dev/null && adb get-state </dev/null >/dev/null 2>&1; then
        if adb uninstall "$PACKAGE" </dev/null >/dev/null 2>&1; then
            echo "Uninstalled $PACKAGE from device."
        else
            echo "$PACKAGE is not installed on the device."
        fi
    else
        echo "Skipped device uninstall (no adb/device)."
    fi

    echo "Removed Moto Desktop Launcher."
}

install_all() {
    local apk="${1:-}"

    local pkgs=()
    command -v adb >/dev/null || pkgs+=("android-tools")
    command -v scrcpy >/dev/null || pkgs+=("scrcpy")
    if ((${#pkgs[@]})); then
        if command -v omarchy >/dev/null; then
            echo "warning: missing ${pkgs[*]} - install with: omarchy pkg add ${pkgs[*]}" >&2
        else
            echo "warning: missing ${pkgs[*]} - install them with your package manager" >&2
        fi
    fi

    install_apk "$apk"

    mkdir -p "$BIN_DIR" "$APP_DIR"

    cat > "$LAUNCHER_BIN" <<'SCRIPT'
#!/usr/bin/env bash
# Starts the Moto Desktop Launcher session on the connected Android device.
# Usage: moto-desktop-launcher [display_id]
#        moto-desktop-launcher uninstall
set -euo pipefail

PACKAGE="io.github.tajeswar27544.motodesktop"

if [[ "${1:-}" == "uninstall" || "${1:-}" == "--uninstall" ]]; then
    rm -f "$HOME/.local/bin/moto-desktop-launcher" "$HOME/.local/bin/moto-desktop-session"
    rm -f "$HOME/.local/share/applications/moto-desktop-launcher.desktop"
    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database "$HOME/.local/share/applications" >/dev/null 2>&1 || true
    fi
    if command -v adb >/dev/null 2>&1 && adb get-state </dev/null >/dev/null 2>&1; then
        adb uninstall "$PACKAGE" </dev/null >/dev/null 2>&1 || true
    fi
    echo "Moto Desktop Launcher uninstalled."
    exit 0
fi

# Configuration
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

echo "Starting Moto Desktop Launcher on display $DISPLAY_ID"
adb shell am start --display "$DISPLAY_ID" -n "$PACKAGE/.HomeActivity" </dev/null
# The system also starts its own home on a new display; re-assert ours.
sleep 2
adb shell am start --display "$DISPLAY_ID" -n "$PACKAGE/.HomeActivity" </dev/null

if [[ -n "$SCRCPY_PID" ]]; then
    wait "$SCRCPY_PID"
fi
SCRIPT

    chmod 755 "$LAUNCHER_BIN"
    # Backward-compatible name used by older installs.
    ln -sfn "$LAUNCHER_BIN" "$SESSION_BIN"

    cat > "$DESKTOP_FILE" <<EOF
[Desktop Entry]
Version=1.0
Type=Application
Name=Moto Desktop Launcher
Comment=Android desktop mode over scrcpy
Exec=$LAUNCHER_BIN
Icon=computer
Terminal=false
Categories=Utility;
StartupNotify=false
EOF

    if command -v update-desktop-database >/dev/null; then
        update-desktop-database "$APP_DIR" >/dev/null 2>&1 || true
    fi

    echo "Installed:"
    echo "  $PACKAGE (APK on the device)"
    echo "  $LAUNCHER_BIN"
    echo "  $DESKTOP_FILE"
    echo
    echo "Run: moto-desktop-launcher"
}

case "${1:-install}" in
    install)
        shift || true
        install_all "${1:-}"
        ;;
    uninstall|--uninstall)
        uninstall
        ;;
    -h|--help)
        usage
        ;;
    *)
        # Allow: ./install.sh app-debug.apk
        if [[ -f "${1:-}" ]]; then
            install_all "$1"
        else
            usage
            exit 2
        fi
        ;;
esac
