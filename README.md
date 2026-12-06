# DND Sync

Synchronize **Do Not Disturb** (*DND*) and **Bedtime Mode** between an Android phone and a Wear OS watch—even across different manufacturers (such as a **Google Pixel** phone paired with a **Samsung Galaxy Watch**).

Official DND and Bedtime Mode sync remains largely siloed to same-brand pairings (Samsung↔Samsung or Pixel↔Pixel). **DND Sync** bridges that gap using Google's persistent Wear OS Data Layer (`DataClient`), queuing updates automatically if your watch temporarily disconnects and reconciling as soon as Bluetooth or Wi-Fi reconnects.

> [!IMPORTANT]
> **Upgrading from v3.x to v4.0.0?** v4.0.0 introduces a new Wear OS Data Layer protocol and refreshed Phone & Watch UI. Update **both** APKs together with `adb install -r` to keep your existing watch permissions. See the [v4.0.0 Migration & Upgrade Guide](docs/MIGRATION.md) and [CHANGELOG.md](CHANGELOG.md).

## Features

- **1-way or 2-way DND Sync** between your Android phone and Wear OS watch.
- **Bedtime Mode Sync (Phone → Watch):** Automatically enables/disables Bedtime Mode on your watch when Bedtime Mode activates on your phone.
- **Trigger Bedtime on DND Fallback:** Optionally activate watch Bedtime Mode whenever phone DND turns on—ideal for Android 15/16+ **Modes** (where legacy Digital Wellbeing notifications may no longer fire) or phones without Digital Wellbeing.
- **Offline Catch-Up & Battery Friendly:** Uses persistent `DataClient` state sync so missed changes catch up on reconnect, and keeps the watch radio quiet when watch-to-phone sync is disabled.
- **Live Status Hero Cards:** Both Phone and Watch apps display the paired device name, live connection & last-synced timestamp, a one-tap manual re-sync button, and read-only DND/Bedtime mode status.
- **Phone → Watch Alarm Sync (Opt-In):** Syncs your phone's next scheduled alarm to the watch (Watch App, **Next Phone Alarm** Watch Face Complication, and silent system `AlarmManager` mirror) and mirrors ringing alarms from any clock app with a Pixel-style horizontal swipe UI (**Swipe Left → Snooze**, **Swipe Right → Dismiss**).
- **Optional Haptic Feedback:** Single subtle vibration click on the watch when synced state updates.

Credits to [@rhaeus](https://github.com/rhaeus), [@DreadedLama](https://github.com/DreadedLama), [@Silleellie](https://github.com/Silleellie), and [@Turtlepaw](https://github.com/Turtlepaw) for the original project and Compose modernization.

## Target & Tested Devices (v4.0.0)

- **Google Pixel 11 Pro XL** paired with **Samsung Galaxy Watch 6 Classic**
- **Google Pixel 11 Pro** paired with **Samsung Galaxy Watch6**

*(Legacy confirmed devices from v3.0.2 and earlier are archived in [CHANGELOG.md](CHANGELOG.md#302---2025-11-25).)*

---

## Setup

**Initial installation requires ADB for the watch permissions.** Once granted, future upgrades using `adb install -r` preserve those permissions automatically.

### Prerequisites

- Download both APKs from the [latest release](https://github.com/mattmarsden/dnd-bedtime-sync/releases/latest):
  - `dndsync-mobile-vX.Y.Z.apk`
  - `dndsync-wear-vX.Y.Z.apk`
- Install [Android SDK Platform Tools (`adb`)](https://developer.android.com/tools/releases/platform-tools) on your computer (Windows users can also use an ADB GUI helper if preferred).
- *(Optional, for Android 14 and earlier)* Keep Digital Wellbeing Bedtime Mode notifications enabled on your phone. On **Android 15/16+ (Pixel Modes)**, if your phone no longer posts a Digital Wellbeing Bedtime notification, enable **Trigger Bedtime on DND** in the Phone app.

### Phone

1. Install `dndsync-mobile-vX.Y.Z.apk` on your phone (via APK installer or `adb install -r dndsync-mobile-vX.Y.Z.apk`).
2. Open **DND Sync** on your phone and tap the **Notification Access Required** banner to grant Notification Access.
   - *If Notification Access is greyed out (Android 13+ Restricted Settings):* Go to **Settings → Apps → DND Sync → ⋮ (top right) → Allow restricted settings**, then return to Notification Access and enable it.
3. Confirm the footer shows **Notification access active** and the Hero Status Card shows your watch once the watch app is installed.

### Watch

Wear OS does not provide a system settings screen for DND listener access or `WRITE_SECURE_SETTINGS`, so both permissions are granted once over ADB:

1. Connect your watch to your computer via Wireless ADB (watch and computer must be on the same local network):
   - Make sure the watch is connected to Wi-Fi *(if your watch keeps sleeping Wi-Fi in favor of Bluetooth, temporarily turn off Bluetooth on the watch or stay on the Wireless debugging screen while connecting)*.
   - Enable Developer Options: **Settings → About watch → Software information → tap Software version 5 times**.
   - In **Settings → Developer options**, enable **ADB debugging** and **Wireless debugging** *(called **Debug over Wi-Fi** on older Wear OS versions)*.
   - **Pair first (required on Wear OS 4+):** Tap **Wireless debugging → Pair new device**, note the **pairing IP:port** and **6-digit pairing code**, and run:
     ```bash
     adb pair <WATCH_IP>:<PAIR_PORT> <PAIR_CODE>
     ```
   - **Then connect using the main port:** Return to the **Wireless debugging** screen, note the **IP address & Port** shown there *(this `<CONNECT_PORT>` is different from `<PAIR_PORT>` and changes whenever Wireless debugging is toggled)*, and run:
     ```bash
     adb connect <WATCH_IP>:<CONNECT_PORT>
     adb devices
     ```
     Confirm `<WATCH_IP>:<CONNECT_PORT>   device` appears in `adb devices`. *(If your phone is also connected over ADB, pass `-s <WATCH_IP>:<CONNECT_PORT>` to each `adb` command below.)*
2. Install the watch APK:
   ```bash
   adb -s <WATCH_IP>:<CONNECT_PORT> install -r dndsync-wear-vX.Y.Z.apk
   ```
   *(If upgrading from a build signed with a different keystore fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, run `adb -s <WATCH_IP>:<CONNECT_PORT> uninstall it.silleellie.dndsync` first, install without `-r`, and run steps 3–4 below.)*
3. Grant **DND Access** (allows listening for and updating DND state on the watch):
   ```bash
   adb -s <WATCH_IP>:<CONNECT_PORT> shell cmd notification allow_listener it.silleellie.dndsync/it.silleellie.dndsync.DNDNotificationService
   ```
4. Grant **Secure Settings Access** (allows toggling native Bedtime Mode on the watch):
   ```bash
   adb -s <WATCH_IP>:<CONNECT_PORT> shell pm grant it.silleellie.dndsync android.permission.WRITE_SECURE_SETTINGS
   ```
5. *(Optional, for Alarm Sync on Wear OS 5 / Android 14+)* Grant **Full-Screen Alarms** if not already allowed via the watch app's Setup Status chip:
   ```bash
   adb shell appops set it.silleellie.dndsync USE_FULL_SCREEN_INTENT allow
   ```
6. Open **DND Sync** on your watch and confirm **DND Access** and **Bedtime (Secure)** both show **Granted** (and your phone appears in the Hero Status Card). If you enable Alarm Sync, also tap **Notifications** in the watch app to grant watch notification access.

> [!IMPORTANT]
> Turn **ADB debugging** and **Wireless debugging** back off on your watch when finished to avoid unnecessary battery drain.

---

## Settings

All sync preferences are managed in the **Phone** app and automatically replicated to your watch:

### Phone → Watch
- **Sync DND to watch:** Mirrors phone Do Not Disturb changes to your watch.
- **Sync Bedtime mode:** Syncs Bedtime Mode when detected via Digital Wellbeing / Modes notifications.
- **Trigger Bedtime on DND:** Toggles watch Bedtime Mode whenever phone DND turns on/off (recommended fallback on Android 15/16+ Pixel Modes or devices without Digital Wellbeing).
- **Sync alarms to watch (Off by default):** Syncs your phone's next scheduled alarm to the Watch App, the **Next Phone Alarm** Watch Face Complication, and a silent watch `AlarmManager` mirror. When any clock app rings on your phone, the watch wakes with Pixel-style swipe controls to **Snooze** (left) or **Dismiss** (right) the phone's alarm.

### Watch → Phone
- **Sync watch DND to phone:** Enables 2-way DND sync so DND changes on your watch update your phone. When disabled, the watch stays silent to conserve battery.

### Feedback
- **Vibrate watch on sync (On by default):** Triggers a single subtle haptic click on the watch when synced state changes.
- **Vibrate watch on alarm (On by default when Alarm Sync is enabled):** Buzzes the watch wrist using `USAGE_ALARM` haptics (bypasses DND & Bedtime Mode).
- **Play alarm sound on watch (Off by default):** Optionally plays an alarm tone on the watch speaker in addition to vibration.

### Watch App
- Displays the paired phone name, connection & last-synced status, one-tap manual re-sync button, read-only DND/Bedtime state, synced Next Alarm card (when Alarm Sync is enabled), and live permission badges. Tapping a denied ADB permission chip opens this setup guide on your phone via Android's `RemoteActivityHelper`.

---

## Development & Releasing

- **UI Design Guidelines:** See [`docs/UI_DESIGN_GUIDELINES.md`](docs/UI_DESIGN_GUIDELINES.md) for Phone & Watch layout standards, copy rules, and visual regression testing practices.
- **Signing Requirement:** Play Services Wearable Data Layer requires both `:mobile` and `:wear` APKs to be signed with the **same keystore** and share the same `applicationId`.
- **Single-Source Versioning:** Both modules read `VERSION_NAME` and `VERSION_CODE` from [`version.properties`](version.properties).
- **Recording Changes (Changie):** Both user-facing changes (`Breaking Changes`, `Added`, `Changed`, `Fixed`, etc.) and internal/build/CI changes (`Technical`) are tracked as individual fragments under `.changes/unreleased/` using [Changie](https://changie.dev/) instead of editing `CHANGELOG.md` directly:
  ```bash
  changie new
  ```
  PRs modifying app modules, Gradle config, scripts, or CI workflows are checked for a change fragment (use `Technical` for internal changes, or add the `skip-changelog` label for trivial edits). See [CONTRIBUTING.md](CONTRIBUTING.md#writing-changelog-fragments-changie) for fragment granularity, formatting conventions, and SemVer `kind` guidelines.
- **Preparing a Release:**
  - **Locally:** Run `./scripts/bump-version.sh` (defaults to `auto` SemVer based on unreleased fragments, or pass `major|minor|patch|X.Y.Z`). This batches `.changes/unreleased/*.yaml` into `.changes/vX.Y.Z.md`, regenerates [`CHANGELOG.md`](CHANGELOG.md), and bumps `VERSION_NAME` and `VERSION_CODE` in [`version.properties`](version.properties).
  - **Via GitHub Actions:** Run the **Prepare Release PR** workflow (`workflow_dispatch`) to batch changes and open a `release/vX.Y.Z` pull request automatically.
- **Publishing a Release:** Pushing a matching git tag (`vX.Y.Z`) triggers GitHub Actions to run tests, validate the tag against `version.properties`, build & sign both APKs, extract release notes from `CHANGELOG.md`, and publish the GitHub Release with SHA-256 checksums.
