# Changelog

All notable changes to **DND Sync** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed
- **Smaller Release APKs (R8 & Resource Shrinking):** Enabled `minifyEnabled` and `shrinkResources` for mobile and Wear OS release builds (with `res/raw/keep.xml` preserving Wear capability discovery and stack trace line numbers retained), reducing release APK sizes by ~85%.
- **Native Gradle Release Signing:** Migrated release APK signing from the third-party Node 20 signing action to native Gradle `signingConfigs` driven by CI secrets, with automatic fallback to the repository debug keystore.
- **CI & Release Workflow Hardening:** Upgraded `softprops/action-gh-release` to `@v3` (Node 24), switched CI/release Gradle steps to `--no-daemon` to eliminate orphan daemon processes, and tracked `gradlew` as executable in git.

### Fixed
- Removed deprecated `package` attributes from mobile and Wear OS `AndroidManifest.xml` files to eliminate Android Gradle Plugin manifest warnings.

## [4.0.0] - 2026-12-04

### Breaking Changes
- **Wear OS Data Layer Migration (`DataClient`):** Replaced legacy fire-and-forget `MessageClient` + Java `Serializable` payloads (`/wear-dnd-sync`) with persistent single-writer `DataClient` paths (`/dnd-sync/config`, `/dnd-sync/state/phone`, `/dnd-sync/state/watch`).
- **Update Both Devices Together:** Because the sync protocol changed, v4.0.0 APKs are not wire-compatible with v3.x APKs. Install both `dndsync-mobile-v4.0.0.apk` and `dndsync-wear-v4.0.0.apk` together using `adb install -r` to preserve existing permissions. See [docs/MIGRATION.md](docs/MIGRATION.md) for the full user upgrade guide.

### Added
- **Offline Queue & Automatic Reconciliation:** DND and Bedtime changes made while your watch is temporarily disconnected now queue automatically via Play Services and catch up as soon as Bluetooth/Wi-Fi reconnects.
- **Synced Watch Preferences:** Phone preferences are now synced once to the watch (`/dnd-sync/config`), allowing the watch to stay completely quiet and save battery when **Sync watch DND to phone** is turned off.
- **v4.0.0 UI Overhaul (Phone & Watch):**
  - Aligned **Hero Status Cards** on both Phone and Watch showing the paired device name (with horizontal marquee scrolling for long names), live connection & last-synced timestamp, a one-tap manual **Re-sync** button, and a clean read-only **DND / Bedtime** status strip.
  - Organized mobile settings into three clear subsections: **Phone → Watch**, **Watch → Phone**, and **Feedback**.
  - Replaced the disabled Notification Permission switch on mobile with a contextual warning banner (shown only when access is missing) and a clean status + version footer (`v4.0.0`) on both devices.
- **Native Remote Link Handoff:** Replaced custom `/open_link` messaging with Jetpack `RemoteActivityHelper` so ADB setup links open reliably on the paired phone.
- **Unified Versioning & Release Notes:** Added root `version.properties` shared by `:mobile` and `:wear`, `CHANGELOG.md`, and helper scripts (`scripts/bump-version.sh`, `scripts/extract-release-notes.sh`).
- **Unit Tests (`:common`):** Added unit tests covering `DataMap` sync models, echo-suppression guard TTL logic, and last-synced timestamp formatting.

### Fixed
- **Independent DND & Bedtime Evaluation:** Turning on Bedtime mode while DND is already active on the watch no longer short-circuits and skips enabling watch Bedtime mode.
- **Deterministic Echo Suppression:** Added a time-bounded `EchoSuppressionGuard` so applying a synced DND state never pings back in a loop.
- **Lifecycle & Concurrency:** Replaced raw background `Thread` + blocking `Tasks.await()` calls with lifecycle-scoped coroutines; fixed `CapabilityClient` listener leaks in both mobile `MainViewModel` and Wear `MainScreen`.
- **Wear Permission Badge Refresh:** Fixed plain `var` state in Wear Compose so permission badges recompose immediately after ADB grants or resuming the app.
- **Notification Listener Hardening:** Added null-safety around `notification.actions` and removed `ongoing|silent` from `disabled_filter_types` so Android 12+ does not suppress silent/ongoing Bedtime notifications.
- **Single Haptic Feedback:** Watch now vibrates at most once per sync batch when vibration feedback is enabled.

### Removed
- Retired leftover internal Power Saver settings code (UI toggle was deprecated and removed in `3.0.2`).
- Removed legacy `PhoneSignal` / `WearSignal` Java `Serializable` DTOs, Apache `commons-lang3`, and unused XML `MainFragment` / preference layouts.

### Target Test Devices (v4.0.0)
- **Google Pixel 11 Pro XL** paired with **Samsung Galaxy Watch 6 Classic**
- **Google Pixel 11 Pro** paired with **Samsung Galaxy Watch6**

## [3.0.2] - 2025-11-25

### Changed
- **Material 3 Expressive & Dynamic Color:** Redesigned mobile settings UI with Material 3 Expressive segmented cards and Android 12+ Dynamic Color support.
- **Deprecated Power Saver Toggle:** Removed the *"Enable Power Save mode with Bedtime"* switch from the mobile UI because Wear OS 4+ Bedtime Mode automatically enters deep sleep and optimizes battery on its own. *(Historical note: legacy Power Saver TODOs—setting screen timeout to 10s and manually disabling tilt-to-wake—were also retired with this setting.)*
- **Adaptive Icons:** Added adaptive launcher icons across mobile and wear modules.
- **CI Build Workflow:** Added initial GitHub Actions workflow to build and sign mobile and wear APKs.

### Archived Confirmed Devices (v3.0.2 & Earlier)
- Nothing Phone (1) (*Android 13*) paired with Samsung Galaxy Watch 4 (*40mm, Wear OS 4.0*)
- OnePlus Nord N30 5G (*Android 14*) paired with Google Pixel Watch 1 (*Wear OS 5*)
- Android Emulator (*Android 15*) paired with Wear OS Emulator (*Wear OS 5*)

## [3.0.1] - 2024-12-01

### Changed
- Migrated Wear OS notification and sync listeners from Java to Kotlin.
- Introduced Gradle version catalog (`gradle/libs.versions.toml`).
- Fixed shared preference synchronization issues between mobile and wear modules.

## [3.0.0] - 2024-11-01

### Changed
- Migrated mobile and Wear OS UIs to Jetpack Compose and Horologist.
- Centralized user preferences in the mobile companion app while turning the Wear OS app into a permission and connection status monitor.
