# DND Sync UI Design Guidelines

This document defines the visual, layout, and copy standards for **DND Sync** across both the **Android Phone (`:mobile`)** and **Wear OS (`:wear`)** apps. It serves as the single source of truth for human contributors and AI-assisted design mockups alike.

---

## 1. Core Principles

1. **Phone & Watch Visual Symmetry:** Both apps should feel like halves of one product. Shared concepts (connection state, last-synced time, live mode readouts, version footer) use matching structure, iconography, and color semantics across both form factors.
2. **End-User Copy Only:** Never leak internal engineering or SDK terminology (such as `DataClient`, `Data Layer`, `MessageClient`, `SharedPreferences`, or `BroadcastReceiver`) into visible UI labels, subtitles, or footers.
3. **Honest Affordances:** Only style elements as buttons, switches, or pills if they are interactive. Read-only state must look cleanly informational—never like a disabled or clickable button.
4. **Target Reference Hardware:** Design and verify layouts against:
   - **Mobile:** Google Pixel 11 Pro / Pixel 11 Pro XL (Material 3 Expressive + Android 12+ Dynamic Color, Light & Dark themes)
   - **Wear OS:** Samsung Galaxy Watch6 (40mm/44mm) & Galaxy Watch 6 Classic (43mm/47mm) (circular OLED `#000000` background, Wear Compose + Horologist)

---

## 2. Hero Status Card (Phone & Watch 1:1 Alignment)

Both `:mobile` and `:wear` lead with an aligned **Hero Status Card**:

| Element | Rule |
| :--- | :--- |
| **Container & Color Semantics** | Rounded `22–24dp` card. Uses `primaryContainer` / `onPrimaryContainer` (Watch: `#284777` / `#D7E3FF`) when connected, and `errorContainer` / `onErrorContainer` (Watch: `#4C1D24` / `#FFB4AB`) when offline. |
| **Leading Device Badge** | Circular translucent container holding the *paired* device icon (watch icon on phone, phone icon on watch). |
| **Title (Line 1) — Paired Device Name** | Displays the paired node's `displayName` on a single line using Compose's **`Modifier.basicMarquee()`**. Never append `"Connected"` to the device name line, so long names like *"Galaxy Watch6 Classic (7A4F)"* or *"Google Pixel 11 Pro XL"* never clip status text. |
| **Subtitle (Line 2) — Sync & Link State** | Displays concise live state (`Connected • Synced just now`, `Syncing…`, or `Offline • Queued` on Phone; `Synced just now`, `Syncing…`, or `Offline • Queued` on Watch) with single-line ellipsis fallback. |
| **Trailing Action — Re-sync Button** | Circular translucent button triggering an immediate manual sync check (`Icons.Rounded.Sync` / `R.drawable.sync`, swapping to a compact `CircularProgressIndicator` while syncing). |
| **Bottom Strip — Read-Only Mode Readout** | Separated from the top row by a subtle adaptive hairline divider (`contentColor.copy(alpha = 0.16f–0.18f)`). Displays **DND** and **Bedtime** status (`Off` / `Active`) using **`Arrangement.SpaceEvenly`** (equal padding left, center, and right), with **no vertical `|` divider**, **no pill/chip backgrounds**, and **no click handlers** (Android does not allow third-party apps to toggle built-in Pixel Bedtime Mode directly). |

---

## 3. Mobile Settings Architecture (`:mobile`)

- **Top App Bar:** App name (`DND Sync`) on the left, clean GitHub repository icon button on the right. Do **not** duplicate the app version badge in the top bar.
- **Contextual Permission Banner:** When Notification Access is missing, show a prominent `errorContainer` banner directly below the Hero Status Card explaining why access is needed; hide the banner completely once granted.
- **Segmented Material 3 Expressive Groups:** Group preferences using `ConfigurationGroup` (`surfaceContainerHigh`, `large` outer corners, `small` inner corners, `2dp` vertical gap) under three distinct headers:
  1. **`Phone → Watch`:** *Sync DND to watch*, *Sync Bedtime mode*, *Trigger Bedtime on DND*
  2. **`Watch → Phone`:** *Sync watch DND to phone* (with dynamic subtitle reflecting battery-saving quiet mode when off)
  3. **`Feedback`:** *Vibrate watch on sync* (kept in its own dedicated subsection separate from sync direction toggles)
- **Footer:** Left side shows compact permission status (`Notification access active` / `Permission needed`); right side shows monospace `vX.Y.Z` (from `BuildConfig.VERSION_NAME`).

---

## 4. Wear OS Layout Architecture (`:wear`)

- **OLED Discipline:** Always use pure black (`#000000`) background inside Horologist `Page` (`ScalingLazyColumn` + `ResponsiveTimeText` + `PositionIndicator` + `Vignette`).
- **Structure (top to bottom):**
  1. Compact app title (`DND Sync`)
  2. Aligned **Watch Hero Status Card** (see Section 2)
  3. `Setup Status` section caption
  4. Color-coded permission chips (`DND Access`, `Bedtime (Secure)`): soft green tint (`#8FD9A8`) when granted; soft red tint (`#FFB4AB`) with `"Tap for ADB Guide"` when denied, launching the setup guide on the phone via Jetpack `RemoteActivityHelper`.
  5. Monospace `vX.Y.Z` footer.
- **State Freshness:** Permission and sync statuses must be backed by Compose state (`mutableStateOf` / `StateFlow`) refreshed on `Lifecycle.State.RESUMED` and `SharedPreferences` listeners—never plain Kotlin `var`s.

---

## 5. UI Change Workflow

1. **Mockup Before Coding:** For non-trivial UI updates, prototype side-by-side Phone + Watch states first (Dark/Light Material You themes, Connected/Offline, Granted/Denied, DND/Bedtime Active/Off) and confirm layout & copy before editing Compose files.
2. **Keep Screens Stateless & Testable:** Keep stateful ViewModels/Play Services calls in the thin top-level `MainScreen(context)` wrapper, and render all UI inside pure stateless `MainScreenContent(...)` / `WatchMainScreenContent(...)` composables so unit and screenshot tests can render every state deterministically.
3. **Verify Visually in CI (Roborazzi):**
   - Screenshot tests live in `mobile/src/test/java/it/silleellie/dndsync/MainScreenScreenshotTest.kt` and `wear/src/test/java/it/silleellie/dndsync/WatchMainScreenScreenshotTest.kt`, with golden PNGs stored in `mobile/src/test/snapshots/` and `wear/src/test/snapshots/`.
   - **Verify locally:** `./gradlew :mobile:verifyRoborazziDebug :wear:verifyRoborazziDebug`
   - **Record locally:** `./gradlew :mobile:recordRoborazziDebug :wear:recordRoborazziDebug`
   - **Record on Linux CI (recommended to avoid OS font drift):** Trigger the **UI Screenshot Diffs** workflow in GitHub Actions with `update_baselines: true` to record and commit canonical Ubuntu-rendered golden PNGs directly to your branch. On subsequent pushes/PRs, any unexpected UI drift fails CI and uploads side-by-side diff PNGs + HTML reports as `roborazzi-screenshot-diffs`.
