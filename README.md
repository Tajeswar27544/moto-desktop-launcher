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

## Build

Open the project in Android Studio, or with Gradle 8.9+ and JDK 17:

```bash
gradle assembleDebug
```

The debug APK lands in `app/build/outputs/apk/debug/`. Every push is also
built by GitHub Actions and the APK is uploaded as a workflow artifact.

## Install

One command sets everything up on the phone and on this machine:

```bash
./scripts/install.sh
```

It:

- installs the APK on the connected Android device (local build, a given APK
  path, or the latest CI artifact via `gh`) and grants the overlay and
  usage-access permissions
- writes `~/.local/bin/moto-desktop-session`
- creates `~/.local/share/applications/moto-desktop-launcher.desktop` ("Moto
  Desktop" in the app menu)
- starts the session in a new shell, detached (no terminal window; the log is
  in `~/.local/state/moto-desktop/session.log`)

Re-running it updates all of the above. Use `--no-start` to skip the last step,
and `./scripts/install.sh path/to/app-debug.apk` to install a specific build.

The session script starts the desktop: it starts a scrcpy display if none is
running, launches Moto Desktop on it, and keeps scrcpy alive.

Optional - to keep the taskbar visible while the phone is locked, enable
**Moto Desktop** under Settings → Accessibility (it only draws the taskbar, it
does not read screen content).

## Uninstall

```bash
./scripts/uninstall.sh
```

## Start manually

```bash
./scripts/start-desktop.sh       # existing display, or starts scrcpy if none
./scripts/start-desktop.sh 3     # or a specific display id
```

Everything is self-contained: the scripts only need `adb`, `scrcpy` and
(optionally) `gh` to download CI builds. No other project is required.

Apps opened from the taskbar or drawer start as resizable freeform windows
that leave room for the taskbar (via `ActivityOptions.setLaunchBounds`).

## Layout

```
app/src/main/java/io/github/tajeswar27544/motodesktop/
app/src/main/AndroidManifest.xml
scripts/install.sh
scripts/start-desktop.sh
scripts/uninstall.sh
.github/workflows/build.yml
RESEARCH.md
```

## License

No license yet - all rights reserved until one is added.
