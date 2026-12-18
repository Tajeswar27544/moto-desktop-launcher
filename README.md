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
adb install -r app-debug.apk

# let the taskbar draw over other apps
adb shell appops set io.github.tajeswar27544.motodesktop SYSTEM_ALERT_WINDOW allow

# optional: recent apps in the taskbar
adb shell appops set io.github.tajeswar27544.motodesktop GET_USAGE_STATS allow
```

CI artifacts are debug builds signed with a fresh debug key on every run, so
Android refuses to update an installed copy: uninstall first
(`adb uninstall io.github.tajeswar27544.motodesktop`) or build locally for
stable updates.

Then start it on a display of the connected device:

```bash
./scripts/start-desktop.sh          # newest scrcpy virtual display
./scripts/start-desktop.sh 3        # or a specific display id
```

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
