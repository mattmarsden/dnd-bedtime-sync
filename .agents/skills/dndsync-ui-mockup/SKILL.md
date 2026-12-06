---
name: dndsync-ui-mockup
description: >-
  Use this skill whenever the user asks to design, mock up, preview, compare, or
  iterate on UI changes for the DND Sync Android Phone (:mobile) or Wear OS (:wear)
  applications before modifying Compose code.
---

# DND Sync UI Mockup Workflow

Follow this procedure to create accurate, interactive side-by-side Android Phone and Wear OS UI mockups grounded in the real codebase and project design guidelines.

## 1. Read Ground Truth First

Before drawing any mockup, read:
1. [UI Design Guidelines](../../../docs/UI_DESIGN_GUIDELINES.md) — treat every rule there as a hard design invariant unless the user explicitly asks to change it.
2. Current UI source files so the "Current" baseline matches production code 1:1:
   - `mobile/src/main/java/it/silleellie/dndsync/MainScreen.kt`
   - `mobile/src/main/res/values/strings.xml`
   - `mobile/src/main/java/it/silleellie/dndsync/Theme.kt`
   - `wear/src/main/java/it/silleellie/dndsync/MainScreen.kt`
   - `wear/src/main/res/values/strings.xml`
   - `version.properties`

## 2. Build the Interactive Mockup Artifact

1. Start from the reusable shell template in [mockup_template.html](./resources/mockup_template.html) (includes the Pixel 11 Pro XL frame, Galaxy Watch 6 Classic bezel with curved `ResponsiveTimeText` + scrollbar arc, Material You Dark/Light/Sage palettes, M3 switches, and `basicMarquee` simulation).
2. Save the generated mockup as a standalone `.html` artifact in the conversation's artifact directory (using `UserFacing: true`, `RequestFeedback: false`)—do **not** commit scratch mockups into the git repository.
3. Include two switchable views in the top bar:
   - **Current (Live Code):** Exact faithful render of the current Compose code in the repo.
   - **Proposed:** The new UI change being reviewed.
4. Keep simulation toggles in the top toolbar outside the device frames:
   - Material You theme selector (Dark Blue, Light Blue, Dark Sage)
   - Permissions (`All Granted` / `Denied State`)
   - Connection link (`Connected` / `Offline`)
   - Live mode states (`Sim DND` / `Sim Bedtime`)

## 3. Enforce Design Checklist Before Presenting

Verify the proposed mockup against `docs/UI_DESIGN_GUIDELINES.md`:
- [ ] Zero internal SDK/engineering jargon (`DataClient`, `Data Layer`, `MessageClient`) in user-facing copy.
- [ ] Version (`vX.Y.Z`) appears once in each device's footer—never duplicated in the top bar.
- [ ] Phone & Watch Hero Status Cards remain 1:1 aligned (`basicMarquee` on paired device name, separated status/synced subtitle, re-sync button, flat `SpaceEvenly` non-clickable DND/Bedtime readout with no vertical divider or pill styling).
- [ ] Mobile groups keep `Phone → Watch`, `Watch → Phone`, and `Feedback` cleanly separated.
- [ ] Long device names (`Galaxy Watch6 Classic (7A4F)` and `Google Pixel 11 Pro XL`) are tested in the mockup to verify no status clipping occurs.

## 4. After User Sign-Off

Once the user approves the mockup:
1. If any design invariant changed, update `docs/UI_DESIGN_GUIDELINES.md` first.
2. Implement the changes in the stateless Compose content functions (`MainScreenContent` / `WatchMainScreenContent`).
3. Update or add Roborazzi screenshot tests (`mobile/src/test/...`, `wear/src/test/...`) and refresh golden baselines via CI.
