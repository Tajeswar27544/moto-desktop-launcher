#!/usr/bin/env bash
# Uninstalls Moto Desktop from the connected Android device.
set -euo pipefail

PACKAGE="io.github.tajeswar27544.motodesktop"

command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }
adb get-state </dev/null >/dev/null 2>&1 || { echo "No Android device connected (adb)" >&2; exit 1; }

if adb uninstall "$PACKAGE" </dev/null >/dev/null 2>&1; then
    echo "Uninstalled $PACKAGE"
else
    echo "$PACKAGE is not installed" >&2
    exit 1
fi
