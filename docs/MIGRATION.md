# DND Sync v4.0.0 Migration & Upgrade Guide

This guide explains what changed in **v4.0.0**, why the integration between your phone and watch was redesigned, and how to upgrade cleanly without losing your existing ADB permissions.

---

## What Changed (In Plain English)

In **v3.0.2 and earlier**, DND Sync sent one-time, fire-and-forget messages between your phone and watch whenever Do Not Disturb (DND) or Bedtime Mode changed. If your watch was out of Bluetooth range or in deep sleep at that exact moment, the message was lost and the two devices stayed out of sync.

**v4.0.0** switches to **Google's persistent Wear OS Data Layer (`DataClient`)** and introduces a refreshed, aligned UI on both Phone and Watch:

| Area | Before (v3.0.2 & earlier) | After (v4.0.0) |
| :--- | :--- | :--- |
| **Temporary disconnect** | Missed messages were dropped permanently until you toggled again. | Changes queue automatically and **reconcile as soon as your watch reconnects**. |
| **Watch battery** | Watch messaged the phone on every DND change even when watch→phone sync was off. | Preferences sync to the watch; when watch→phone sync is off, **the watch stays quiet**. |
| **Bedtime + DND overlap** | Turning on Bedtime while DND was already active could skip enabling Bedtime on the watch. | DND and Bedtime states are evaluated independently using per-mode timestamps. |
| **Live status & feedback** | No visibility into current synced modes or last sync time. | Aligned **Hero Status Cards** on Phone & Watch show paired device name, live DND/Bedtime readout, last-synced time, and a one-tap **Re-sync** button. |
| **Watch permission status** | Returning to the watch app didn't always refresh Granted/Denied badges. | Badges recompose live and open the ADB guide via Android's native **Remote Activity** handoff. |
| **App versioning** | Phone and Watch had no visible version readout and mismatched internal numbers. | Single-source **`v4.0.0`** version shown cleanly in both footers and release filenames. |

---

## How Sync Works in v4.0.0

```mermaid
flowchart LR
    subgraph Phone["Android Phone"]
        P_UI["DND Sync App Settings"]
        P_SYS["Phone DND & Bedtime State"]
    end

    subgraph Layer["Wear OS Persistent Data Layer (Automatic Queue & Sync)"]
        CFG["Synced Preferences (/dnd-sync/config)"]
        PS["Phone State (/dnd-sync/state/phone)"]
        WS["Watch State (/dnd-sync/state/watch)"]
    end

    subgraph Watch["Wear OS Watch"]
        W_SYS["Watch DND & Bedtime Mode"]
    end

    P_UI -->|"Saved once when changed"| CFG
    CFG -->|"Cached locally on watch"| Watch
    P_SYS -->|"Instant when connected, queued if offline"| PS
    PS -->|"Applies DND & Bedtime"| W_SYS
    W_SYS -->|"Only sent when Watch -> Phone sync is enabled"| WS
    WS -->|"Applies DND on phone"| P_SYS
```

### Offline Catch-Up Example

```mermaid
sequenceDiagram
    participant Phone as Android Phone
    participant Layer as Wear OS Data Layer
    participant Watch as Wear OS Watch

    Note over Phone,Watch: Watch temporarily disconnects overnight or in deep sleep
    Phone->>Layer: Bedtime Mode turned OFF (07:00)
    Note over Layer: Queued safely until Watch reconnects
    Watch-->>Layer: Bluetooth / Wi-Fi reconnects (07:02)
    Layer->>Watch: Delivers latest Phone State (Bedtime OFF)
    Watch->>Watch: Disables Bedtime and DND
```

### Ping-Pong Echo Prevention

When one device applies a synced DND change, Android immediately fires that device's local DND listener. v4.0.0 records the remote update in an `EchoSuppressionGuard` (3-second TTL) before applying it, preventing circular bounce-back writes between phone and watch.

---

## How to Upgrade from v3.x to v4.0.0

> [!IMPORTANT]
> **Update both your Phone and Watch APKs together.** v4.0.0 uses a new sync protocol and will not communicate with v3.x builds.

### Will I Lose My Watch ADB Permissions?

**No—as long as you install over the existing app** instead of uninstalling first, Android preserves both your **Notification Listener** grant and **`WRITE_SECURE_SETTINGS`** grant.

1. **Phone:** Install `dndsync-mobile-v4.0.0.apk` over your existing app (via APK installer or `adb install -r dndsync-mobile-v4.0.0.apk`).
2. **Watch:** Install `dndsync-wear-v4.0.0.apk` over your existing app via ADB:
   ```bash
   adb install -r dndsync-wear-v4.0.0.apk
   ```
3. **Verify:**
   - Open **DND Sync** on your phone → verify `v4.0.0` in the footer, check that your watch appears in the Hero Status Card, and review toggles under **Phone → Watch**, **Watch → Phone**, and **Feedback**.
   - Open **DND Sync** on your watch → verify `v4.0.0` at the bottom, confirm **DND Access** and **Bedtime (Secure)** show **Granted**, and tap the **Re-sync** icon if you want an immediate sync check.
   - *(Only if you uninstalled the watch app before installing)* Re-run the two ADB grant commands in [README.md](../README.md#watch).

---

## Known Platform Limitations

- **Initial Watch ADB Setup:** Wear OS still has no user-facing settings screen for DND listener access and restricts native Bedtime toggles to system-privileged apps, so initial ADB grants remain necessary on first install.
- **Sideloaded Distribution:** Google Play blocks ADB-dependent Wear OS apps and enforces `targetSdk 35+`, where Android converts `setInterruptionFilter()` into an additive-only `AutomaticZenRule` that can no longer turn off manual or scheduled system DND modes. Keeping sideloaded builds at `targetSdk 33` preserves full 2-way DND sync.
- **Android 15/16+ Pixel Modes:** Google has transitioned Bedtime Mode from Digital Wellbeing into system **Settings → Modes**, which may no longer post legacy Digital Wellbeing notifications. If your phone does not trigger Bedtime sync directly, enable **Trigger Bedtime on DND** under **Phone → Watch** as a reliable fallback.
- **Retired Power Saver Toggle:** Removed from the UI in v3.0.2 (and retired from code in v4.0.0) because Wear OS 4+ Bedtime Mode already manages deep sleep natively.
