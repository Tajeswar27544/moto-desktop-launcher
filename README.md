# Moto Desktop Launcher

An Android launcher for **desktop mode**: a taskbar, an app drawer and
windowed apps on external or virtual displays - useful for Android desktop
mode, scrcpy virtual displays and DeX-like setups.

> Status: MVP (v0.4). See [RESEARCH.md](RESEARCH.md) for the technical
> investigation, verified behavior on Android 16 and the roadmap.

## What it does

- Registers as a home app for the primary display (`HOME`) and for secondary
  displays (`SECONDARY_HOME`).
- Draws a **taskbar overlay** (`SYSTEM_ALERT_WINDOW`) on the desktop display, so
  it stays visible above full-screen and freeform apps: Apps button,
  pinned/recent apps and a clock.
- **App drawer**: every launchable app; tap to launch on the display,
  long-press to pin.
- **Recent apps** from `UsageStatsManager` when usage access is granted,
  otherwise from apps launched by this launcher.
- **Accessibility renderer** (optional): when the Moto Desktop accessibility
  service is enabled, the taskbar is drawn as an accessibility overlay, which
  stays visible even while the phone is locked - normal app overlays are hidden
  by the keyguard. The service only draws the taskbar; it does not read screen
  content.
- No external dependencies.

## Requirements

- A Motorola/Android device connected over USB with debugging enabled
- Linux with `adb` (`android-tools`) and `scrcpy`
- Optional: `gh` (to download the latest CI APK), `update-desktop-database`

## Install

One line:

```bash
curl -fsSL https://raw.githubusercontent.com/Tajeswar27544/moto-desktop-launcher/main/moto-desktop-launcher-install.sh | bash
```

Or from a clone:

```bash
git clone https://github.com/Tajeswar27544/moto-desktop-launcher
cd moto-desktop-launcher
./moto-desktop-launcher-install.sh
```

The installer:

- installs the APK on the connected Android device (local build, a given APK
  path, or the latest CI artifact via `gh`) and grants overlay/usage-access
- writes `~/.local/bin/moto-desktop-launcher` (session launcher)
- creates `~/.local/share/applications/moto-desktop-launcher.desktop`

Re-running it updates everything. Pass an APK path to install a specific build:

```bash
./moto-desktop-launcher-install.sh install path/to/app-debug.apk
```

Optional - to keep the taskbar visible while the phone is locked, enable
**Moto Desktop** under Settings → Accessibility (it only draws the taskbar; it
does not read screen content).

## Usage

- Launch **Moto Desktop Launcher** from the app menu, or run `moto-desktop-launcher`.
- Run `moto-desktop-launcher <display_id>` to target a specific display.
- The session script starts a scrcpy display if none is running, launches Moto
  Desktop on it, and keeps scrcpy alive.

## Configuration

Environment variables (used when starting the session):

```bash
MOTO_RESOLUTION=1920x1080 MOTO_DENSITY=240 MOTO_BITRATE=30M moto-desktop-launcher
```

## Uninstall

```bash
moto-desktop-launcher uninstall
# or: ./moto-desktop-launcher-install.sh uninstall
```

## Build

Open the project in Android Studio, or with Gradle 8.9+ and JDK 17:

```bash
gradle assembleDebug
```

The debug APK lands in `app/build/outputs/apk/debug/`. Every push is also
built by GitHub Actions and the APK is uploaded as a workflow artifact.

## Layout

```
moto-desktop-launcher-install.sh   # CLI installer (curl-able)
app/src/main/java/io/github/tajeswar27544/motodesktop/
app/src/main/AndroidManifest.xml
scripts/install.sh                 # wrapper -> top-level installer
scripts/start-desktop.sh           # standalone session script (kept in sync)
scripts/uninstall.sh               # wrapper -> top-level installer
.github/workflows/build.yml
RESEARCH.md
```

## License

No license yet - all rights reserved until one is added.
