#!/usr/bin/env bash
# Convenience wrapper: installs Moto Desktop Launcher from this checkout.
# Prefer the top-level installer:
#   ./moto-desktop-launcher-install.sh [install|uninstall] [apk_path]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
exec "$ROOT/moto-desktop-launcher-install.sh" install "$@"
