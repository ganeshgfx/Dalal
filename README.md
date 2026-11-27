# Dalal

**Dalal** is an Android link dispatcher that intercepts `http`/`https` URLs and lets you choose which app opens them — including apps that are currently **disabled**. It uses [Shizuku](https://shizuku.rikkuness.net/) to temporarily enable a disabled app, launch the link into it, and move on.

---

## Why?

Android only shows enabled apps in the share/open-with sheet. If you keep browsers or link-handler apps disabled to save resources, you're stuck. Dalal surfaces them anyway, enables the target on the fly via Shizuku, dispatches the link, and you're done.

---

## Features

- **Intercepts links** – registers as an `ACTION_VIEW` handler for `http`/`https` and an `ACTION_SEND` handler for shared text
- **Shows disabled apps** – queries `PackageManager` with `MATCH_DISABLED_COMPONENTS` to find handlers that are normally hidden
- **Enables on demand** – uses a Shizuku UserService (`pm enable`) to enable the target package, dispatches the link, then leaves the state as-is
- **Auto-open rules** – configure per-domain/URL-pattern rules to skip the picker and always open in a specific app
- **Additional & excluded apps** – manually pin extra apps to always appear, or hide apps you never want to see
- **Show all supported apps** – toggle to list every installed app that could handle the link, not just disabled ones
- **Material 3 UI** – Compose bottom-sheet picker with haptic feedback, smooth animations, and adaptive theming (light / dark / system)
- **No root required** – Shizuku works with ADB or in rooted mode; no persistent root shell needed

---

## Requirements

| Requirement | Detail |
|---|---|
| Android | 15+ (minSdk 35) |
| Shizuku | 11+ installed and running (ADB or root mode) |
| Shizuku permission | Granted on first launch |

---

## Setup

1. Install [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api) and start it (via wireless ADB or root)
2. Install Dalal (sideload APK from [Releases](../../releases))
3. Open Dalal — grant Shizuku permission when prompted
4. Set Dalal as your default browser / link handler (Settings → Apps → Default apps → Browser)
5. Open any link — the Dalal bottom sheet appears; tap a (possibly disabled) app to open it

---

## How It Works

```
Link/URL arrives via ACTION_VIEW or ACTION_SEND
        │
        ▼
LinkReceiverActivity / ShareReceiverActivity
        │
        ▼
DispatcherViewModel
  ├── AppRepository.findHandlers()         ← MATCH_DISABLED_COMPONENTS
  ├── AutoOpenRule.findBestMatch()         ← skip picker if rule matches
  └── user taps app
        │
        ├── app.isEnabled → dispatchLink() directly
        └── app.isDisabled
              │
              ▼
        ShizukuManager.enablePackageAsync()
              │
              ▼
        IPackageManagerService (UserService via Shizuku)
              │
              ▼
        AppRepository.resolveActivityAfterEnable()
              │
              ▼
        LinkRepository.dispatchLink()
```

---

## Permissions

| Permission | Reason |
|---|---|
| `QUERY_ALL_PACKAGES` | Required to list disabled packages on Android 11+ |
| Shizuku UserService | Needed to call `pm enable` on a disabled package |

No internet, no analytics, no telemetry.

---

## Building

```bash
git clone https://github.com/ganeshgfx/Dalal.git
cd Dalal
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/
```

Requires Android Studio Ladybug or later, SDK 37.

---

## Releasing

Releases are published to GitHub via [`scripts/release.sh`](scripts/release.sh).

**Prerequisites:**
- [`gh` CLI](https://cli.github.com/) installed and authenticated (`gh auth login`)
- `keystore.properties` in the repo root with valid signing config

**Run:**
```bash
./scripts/release.sh "Initial release"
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
