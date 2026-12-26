#!/usr/bin/env bash
# Convenience wrapper: uninstalls Moto Desktop Launcher.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
exec "$ROOT/moto-desktop-launcher-install.sh" uninstall "$@"
