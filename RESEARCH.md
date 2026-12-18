# Research: a desktop-mode launcher for Android

Goal: replace Motorola's secondary-display launcher (currently opened by
`moto-desktop` over scrcpy) with our own Android launcher that provides a
desktop experience: a persistent taskbar, an app drawer (start menu), windowed
apps and per-display wallpaper.

This document records what was verified on the test device, how Android
composes desktop mode, which APIs a normal (non-system) app can use, and the
architecture and roadmap we chose.

## Test device

- Motorola moto g86 power 5G, Android 16 (API 36), Smart Connect / Ready For.
- scrcpy 5.0.1 creates a virtual display (1920x1080 by default here, density
  configurable via `--new-display=WxH/DPI`).
- The display is type `VIRTUAL`, `FLAG_TRUSTED`,
  `FLAG_SHOULD_SHOW_SYSTEM_DECORATIONS`, owned by `com.android.shell`
  (verified with `adb shell dumpsys display`).

## How desktop mode is composed on Android

### 1. A launcher per display

Android resolves a "home" activity per display. On the primary display it uses
`android.intent.category.HOME`; on secondary displays it uses the hidden
`android.intent.category.SECONDARY_HOME`.

Verified on the test device:

```
adb shell cmd package query-activities -a android.intent.action.MAIN \
    -c android.intent.category.SECONDARY_HOME
```

returned Motorola's `com.android.launcher3.secondarydisplay.SecondaryDisplayLauncher`
and, once enabled, `com.farmerbb.taskbar.activity.SecondaryHomeActivity`.
So a launcher becomes the secondary display's home by declaring

```xml
<intent-filter>
    <action android:name="android.intent.action.MAIN" />
    <category android:name="android.intent.category.SECONDARY_HOME" />
    <category android:name="android.intent.category.DEFAULT" />
</intent-filter>
```

When several apps match, the system prefers the default home package; other
candidates only win if explicitly started or made default.

### 2. Windowing mode

Android 16 supports setting the windowing mode of a display:

```
adb shell wm set-display-windowing-mode -d <display_id> 5   # freeform/desktop
```

Verified: with mode 5, apps launched on the display open as resizable freeform
windows (`mode=freeform` in `dumpsys activity activities`), and the launcher
home stays visible behind them.

### 3. The system taskbar

AOSP SystemUI (`com.android.wm.shell.taskbar`) provides the tablet/desktop
taskbar. On this phone it is not available: with
`force_desktop_mode_on_external_displays=1` plus freeform mode there were zero
taskbar windows, so our launcher must draw its own taskbar.

### 4. Motorola's desktop

Motorola's Smart Connect desktop home is
`com.motorola.mobiledesktop/...DesktopModeLauncherActivity`. It is protected by
the signature permission `com.motorola.permission.ACCESS_DESKTOP`, held only by
Motorola's own apps, so neither adb nor a normal app can start it. Its taskbar
implementation lives in `com.motorola.mobiledesktop` (`com.motorola.taskbar.*`).

## API notes for a normal app

- **Registering as home**: `MAIN` + `HOME` (primary) and `MAIN` +
  `SECONDARY_HOME` (secondary displays), both with `DEFAULT`.
- **Package visibility**: Android 11+ needs `<queries>` for the launcher intent,
  or `QUERY_ALL_PACKAGES`:
  ```xml
  <queries>
      <intent>
          <action android:name="android.intent.action.MAIN" />
          <category android:name="android.intent.category.LAUNCHER" />
      </intent>
  </queries>
  ```
- **Launching apps on the desktop display**: `startActivity()` from an activity
  running on that display, with `FLAG_ACTIVITY_NEW_TASK`; the new task opens on
  the caller's display. `ActivityOptions` windowing-mode setters are hidden
  APIs, but on a freeform display apps launch freeform by default.
- **Taskbar designs**:
  1. Draw the bar inside the home activity's window. Simple, no permissions,
     but it is only visible where apps do not cover it.
  2. Draw the bar as an overlay window (`TYPE_APPLICATION_OVERLAY`) from a
     foreground service, using a display context
     (`createDisplayContext(display)`). It stays above apps, but needs
     `SYSTEM_ALERT_WINDOW` (grantable by the user in settings) and per-display
     overlay support must be verified.
- **Recent apps**: `UsageStatsManager` needs the `PACKAGE_USAGE_STATS` appop;
  an `AccessibilityService` can observe window changes; or the launcher can
  simply remember what it launched (no permissions). The MVP uses the latter.
- **Wallpaper**: `WallpaperManager` on a display context; the default window
  background already shows the display wallpaper if the activity is
  transparent.
- **Recents/back/home keys**: the launcher activity receives HOME; the system
  navigation bar still exists on the virtual display.

## Prior art

- **farmerbb/Taskbar** - the classic open-source Android taskbar with desktop
  mode support; its `SecondaryHomeActivity` uses `SECONDARY_HOME`. Good source
  of ideas, but its 2022 release does not run correctly on Android 16 (it was
  tested on the device: activity loop, process frozen, no taskbar window).
- **libtaskbar** - a library extracted from Taskbar to embed it in launchers.
- **Lawnchair** - modern open-source Launcher3 fork with large-screen support.
- **AOSP Launcher3** - the platform launcher; its large-screen/taskbar code is
  the reference for the system taskbar.
- **Motorola Smart Connect / Samsung DeX** - closed-source references for the
  expected UX.

## Architecture (v0.1)

Single module, no external dependencies (pure `android.*`), so it builds with a
minimal toolchain:

```
HomeActivity
├── root FrameLayout
│   ├── drawer overlay (GridView of launchable apps)
│   └── taskbar (LinearLayout, bottom)
│       ├── "Apps" button  -> toggles the drawer
│       ├── recent apps   -> launched apps remembered in SharedPreferences
│       └── clock
```

- The activity is registered for HOME and SECONDARY_HOME.
- Launching an app uses its launcher intent with `FLAG_ACTIVITY_NEW_TASK`, so it
  opens on the display the launcher runs on.
- Recents are tracked by the launcher itself; no usage-stats permission yet.

## Roadmap

- **0.1 (this scaffold)** - home + app drawer + taskbar inside the home window.
- **0.2** - overlay taskbar service (persistent over apps), pinned apps,
  long-press to close/remove, wallpaper handling.
- **0.3** - recents via usage stats, keyboard shortcuts, settings screen,
  taskbar auto-hide.
- **1.0** - multi-display polish, tests, docs.

## Open questions / risks

- Home resolution on secondary displays: the default home package wins, so our
  launcher has to be started explicitly on the display (as `moto-desktop`
  does) or be set as the user's default home.
- Overlay windows on non-default displays may be restricted; prototype early.
- Android 16 desktop-windowing internals are partly hidden; the plan avoids
  private APIs and relies on platform defaults.
- The navigation bar on the virtual display may be 3-button or gesture based
  depending on the device configuration.
