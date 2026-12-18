# Moto Desktop Launcher

An Android launcher for **desktop mode**: a taskbar, an app drawer and
windowed apps on external or virtual displays - useful for Android desktop
mode, scrcpy virtual displays and DeX-like setups.

> Status: early scaffold (v0.1). See [RESEARCH.md](RESEARCH.md) for the
> technical investigation, verified behavior on Android 16 and the roadmap.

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
- No external dependencies.

## Build

Open the project in Android Studio, or with Gradle 8.9+ and JDK 17:

```bash
gradle assembleDebug
```

The debug APK lands in `app/build/outputs/apk/debug/`. Every push is also
built by GitHub Actions and the APK is uploaded as a workflow artifact.

## Install on the phone

```bash
./scripts/install.sh      # installs the APK (local build, or latest CI artifact via gh)
./scripts/start-desktop.sh # start it on the newest scrcpy display
```

`install.sh` also grants the overlay and usage-access permissions. Pass an APK
path to install a specific build: `./scripts/install.sh path/to/app-debug.apk`.

Uninstall:

```bash
./scripts/uninstall.sh
```

Then start it on a display of the connected device:

```bash
./scripts/start-desktop.sh          # newest scrcpy display, else newest secondary display
./scripts/start-desktop.sh 3        # or a specific display id
```

It never opens on the phone's own display unless you pass `0` explicitly.

If no desktop display is running yet, create one with scrcpy first:

```bash
scrcpy --new-display=1920x1080/240 --video-bit-rate=30M --keep-active
```

Everything is self-contained: the scripts only need `adb` (and `gh` to download
CI builds). No other project is required.

Apps opened from the taskbar or drawer start as resizable freeform windows
that leave room for the taskbar (via `ActivityOptions.setLaunchBounds`).

## Layout

```
app/src/main/java/io/github/tajeswar27544/motodesktop/HomeActivity.java
app/src/main/AndroidManifest.xml
scripts/start-desktop.sh
.github/workflows/build.yml
RESEARCH.md
```

## License

No license yet - all rights reserved until one is added.
