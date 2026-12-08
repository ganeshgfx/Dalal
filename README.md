# Dalal

**Dalal** is an Android link/file dispatcher and app freezer that lets you keep rarely used or battery-heavy apps **disabled** until you actually need them. It intercepts `http`/`https` links, shared text, and files ("Open With"), and provides home-screen shortcuts/widgets — enabling the target app on the fly via [Shizuku](https://shizuku.rikkuness.net/) and optionally re-disabling it after your screen locks.

---

## Why?

Android hides disabled apps from the launcher, share sheet, and "Open With" dialog. If you disable browsers, readers, or heavy apps to save battery and background resources, you normally have to manually re-enable them every time. Dalal surfaces them anyway, enables the chosen app on demand via Shizuku, launches your link/file/app, and can automatically disable selected apps again after the screen turns off.

---

## Features

- **App manager home screen** – browse installed and disabled apps with **fuzzy search**, package filtering, pinned apps, lazy-loaded cached icons, and one-tap enable/disable/launch
- **Custom home screen launcher** – optional default Android launcher (`LauncherActivity` / `LauncherScreen`) over your live wallpaper with translucent glass surfaces and cross-window blur, clock/date header, pinned home apps, one-tap freeze-all, and a swipe-up app drawer with fuzzy search and **All / Frozen / Active** filters
- **Intercepts links & shares** – registers as an `ACTION_VIEW` handler for `http`/`https` and an `ACTION_SEND` handler for shared text
- **Open With for files** – handles `ACTION_VIEW` (`content`/`file`), `ACTION_SEND`, and `ACTION_SEND_MULTIPLE` (`*/*`) so disabled apps can open or receive files
- **Auto-open rules** – configure per-domain/URL-pattern rules for links and MIME/extension rules for files to skip the picker and launch directly
- **Home screen shortcuts & widgets** – pin any app as a launcher shortcut or widget (`AppShortcutWidgetProvider`) that enables the app via Shizuku if disabled and launches it, plus a **Disable All** widget (`DisableAllWidgetProvider`) to freeze your auto-disable list in one tap
- **Auto-disable on screen lock** – optional foreground monitor (`ScreenLockMonitorService`) that automatically disables selected apps after a configurable delay when the screen locks
- **Additional & excluded apps** – pin extra apps to always appear in the picker, hide apps you never want to see, or toggle **Show all supported apps**
- **Shizuku fork integration** – supports `thedjchi/Shizuku` start/stop broadcast intents with optional auto-start before use and auto-stop after use
- **Backup & restore** – export and import Dalal settings and rules
- **Material 3 & glass UI** – Compose UI, translucent glass/blur sheets and overlays (`AutoOpeningOverlay`), with adaptive theming (light / dark / system)
- **No root required** – Shizuku works with wireless ADB or root mode; no persistent root shell needed

---

## Requirements

| Requirement | Detail |
|---|---|
| Android | 15+ (minSdk 35) |
| Shizuku | 11+ installed and running (ADB or root mode; `thedjchi/Shizuku` supported for auto-start/stop) |
| Shizuku permission | Granted on first launch |

---

## Setup

1. Install [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api) (or a supported fork like `thedjchi/Shizuku`) and start it via wireless ADB or root
2. Install Dalal (sideload APK from [Releases](../../releases))
3. Open Dalal — tap the Shizuku status banner or open **Settings** to grant Shizuku permission
4. *(Optional)* Set Dalal as your default browser / link handler (**Settings → Apps → Default apps → Browser**) or default home launcher (**Settings → Launcher → Set as Default Launcher**)
5. Manage, pin, or disable apps from the home screen, launch frozen apps from the app drawer or widgets, or open any link/file to pick a (possibly disabled) app from the Dalal bottom sheet

---

## How It Works

```
Link / File / Shortcut / Launcher event arrives
  ├── http(s) / text ──► LinkReceiverActivity / ShareReceiverActivity ──► DispatcherViewModel
  ├── file / share   ──► OpenWithReceiverActivity                       ──► OpenWithViewModel
  ├── widget / pin   ──► ShortcutLaunchActivity
  └── home / drawer  ──► LauncherActivity                               ──► LauncherScreen
        │
        ▼
  Find handlers (MATCH_DISABLED_COMPONENTS) & check AutoOpenRule / AutoOpenFileRule
        │
        ├── app.isEnabled  ──► launch / dispatch directly
        └── app.isDisabled ──► ShizukuManager (auto-start fork if configured)
                                 └── IPackageManagerService (UserService: enable package)
                                       └── resolve activity & dispatch / launch

Disable / Freeze triggered (Screen turns off / Disable-All widget / Launcher Freeze-All)
  └── ScreenLockMonitorService / DisableAllWidgetActivity / LauncherActivity
        └── disable selected apps via Shizuku
```

---

## Permissions

| Permission | Reason |
|---|---|
| `QUERY_ALL_PACKAGES` | List installed and disabled packages on Android 11+ |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Run `ScreenLockMonitorService` to auto-disable apps after screen lock |
| `POST_NOTIFICATIONS` | Display the persistent notification required for the screen-lock monitor service |
| `RECEIVE_BOOT_COMPLETED` | Restart `ScreenLockMonitorService` after device reboot or app update |
| `WAKE_LOCK` | Complete scheduled auto-disable operations when the screen is off |
| Shizuku UserService | Enable/disable packages without root |

No internet permission, no analytics, no telemetry.

---

## Building & Development

```bash
git clone https://github.com/ganeshgfx/Dalal.git
cd Dalal
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/
```

Requires Android Studio Ladybug or later, SDK 37 (`compileSdk` 37, `minSdk` 35).

Helper scripts in [`scripts/`](scripts/):

```bash
# Build debug APK and install on a connected device (supports -s SERIAL, -l/--logs, -c/--clean)
./scripts/dev.sh

# Build release APK and install on a connected device (supports -s SERIAL, -l/--logs, -c/--clean)
./scripts/install-release.sh
```

---

## Releasing

Releases are published to GitHub via [`scripts/release.sh`](scripts/release.sh).

**Prerequisites:**
- [`gh` CLI](https://cli.github.com/) installed and authenticated (`gh auth login`)
- `keystore.properties` in the repo root with valid signing config

**Run:**
```bash
./scripts/release.sh "Release title"
```
(Reads `versionName` from `app/build.gradle.kts` for the git tag.)

The script will:
1. Build a signed release APK via `./gradlew assembleRelease`
2. Create and push a git tag
3. Auto-generate release notes from commits since the last tag
4. Upload the APK to a new GitHub Release

Pre-built APKs are available on the [Releases page](../../releases).

---

## Contributing

PRs welcome. Open an issue first for non-trivial changes.

---

## AI Disclosure

Parts of this project (README, release tooling, and code scaffolding) were written with the assistance of AI tools. All logic was reviewed and verified by the author.

---

## License

[MIT](LICENSE)
