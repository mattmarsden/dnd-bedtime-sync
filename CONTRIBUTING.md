# Contributing to DND Sync

Thanks for contributing to **DND Sync**! This guide covers the project layout, local verification commands, and how to write clean [Changie](https://changie.dev/) changelog fragments for pull requests.

---

## Project Structure

- `:common` — Shared Wear OS Data Layer paths, models, preference keys, echo-suppression guard, and pure-JVM unit tests.
- `:mobile` — Android companion app (`NotificationListenerService`, `WearableListenerService`, Jetpack Compose Material 3 UI, and unit tests).
- `:wear` — Wear OS watch app (Jetpack Compose for Wear OS, `WearableListenerService`, Pixel-style alarm swipe UI, Watch Face Complication, and silent `AlarmManager` mirror).

### Key Build Invariants
- **Same Keystore & `applicationId`:** Google Play Services Wearable Data Layer requires `:mobile` and `:wear` APKs to be signed with the **same keystore** and share the same `applicationId` (`it.silleellie.dndsync`).
- **Why `targetSdk` is `33`:** Both `:mobile` and `:wear` intentionally keep `targetSdk 33` so `NotificationManager.setInterruptionFilter()` retains global DND toggle capability instead of Android 15's additive-only implicit `AutomaticZenRule`.
- **Single-Source Versioning:** Both modules read `VERSION_NAME` and `VERSION_CODE` from [`version.properties`](version.properties).

---

## Local Verification

Run unit tests and assemble both debug APKs before opening a PR:

```bash
./gradlew :common:test :mobile:test
./gradlew :mobile:assembleDebug :wear:assembleDebug
```

When testing on physical hardware (e.g., Pixel phone + Galaxy Watch), always update **both** devices together using `adb install -r` so existing watch permissions are preserved:

```bash
adb -s <PHONE_SERIAL> install -r mobile/build/outputs/apk/debug/dndsync-mobile-v*-debug.apk
adb -s <WATCH_SERIAL> install -r wear/build/outputs/apk/debug/dndsync-wear-v*-debug.apk
```

---

## Writing Changelog Fragments (Changie)

We use [Changie](https://changie.dev/) to manage [`CHANGELOG.md`](CHANGELOG.md) and GitHub release notes. **Do not edit `CHANGELOG.md` directly**—CI verifies that `CHANGELOG.md` matches `.changes/`.

### 1. Granularity: One Fragment per Distinct Change
Create **one `.yaml` fragment per distinct user-facing feature, behavior change, or bug fix**:
- A small bug-fix PR usually needs **1 fragment**.
- A larger feature PR that introduces several user-facing capabilities (for example: a new sync protocol, a new watch UI screen, a watch face complication, and new settings) should include **multiple focused fragments**—one per capability—rather than a single terse catch-all sentence.
- Write from the **user's perspective** (what changed, default behavior, and why it matters), not just file names or internal refactors.

### 2. Entry Formatting Style
[`.changie.yaml`](.changie.yaml) renders each fragment as `- {{.Body}}` under its kind heading. Match the bold-title convention used throughout [`CHANGELOG.md`](CHANGELOG.md):

```text
**Short Feature or Fix Title:** Clear explanation of what changed, important defaults or caveats, and why it helps the user.
```

**Good:**
> `**Pixel-Style Watch Alarm Swipe UI & Remote Snooze/Dismiss:** Added a full-screen Wear OS alarm screen with a horizontal drag pill (**Swipe Left → Snooze**, **Swipe Right → Dismiss**), haptic confirmation, and lock-screen-safe remote execution on the paired phone.`

**Avoid:**
> `Added alarm sync and watch UI.` *(Too brief—loses user-facing details in release notes.)*

### 3. Choosing the Right `kind` (SemVer Impact)
Release preparation (`./scripts/bump-version.sh` or the **Prepare Release PR** workflow) uses `changie batch auto` to compute the next semantic version directly from fragment kinds defined in [`.changie.yaml`](.changie.yaml):

| `kind` | Auto SemVer Bump | When to Use |
| :--- | :--- | :--- |
| `Breaking Changes` | **major** (`X.0.0`) | Wire-incompatible protocol changes, removed settings, or required migration steps. |
| `Added` | **minor** (`x.Y.0`) | New user-facing features, settings, complications, or test coverage worth calling out. |
| `Changed` | **minor** (`x.Y.0`) | Intentional changes to existing UX, defaults, or behavior. |
| `Deprecated` | **minor** (`x.Y.0`) | Features scheduled for removal in a future release. |
| `Removed` | **minor** (`x.Y.0`) | Retired features or legacy settings (non-breaking). |
| `Fixed` | **patch** (`x.y.Z`) | Bug fixes, crash fixes, race conditions, or edge-case hardening. |
| `Security` | **patch** (`x.y.Z`) | Security-related fixes or permission hardening. |

> [!TIP]
> Avoid selecting `Changed` for pure bug fixes—use `Fixed` so automated releases bump the **patch** version rather than **minor**.

### 4. Creating Fragments

**With the Changie CLI (recommended):**
```bash
changie new
```
Run `changie new` once per distinct bullet you want in the release notes.

**Manually (if `changie` is not installed):**
Create one or more `.yaml` files under `.changes/unreleased/` named `<Kind>-YYYYMMDD-HHMMSS.yaml`:

```yaml
kind: Added
body: '**Feature Name:** Clear user-facing description of the change.'
time: 2026-12-05T04:35:01.000000000-08:00
```

> [!NOTE]
> Wrap `body` in single quotes (`'...'`) whenever it contains colons (`:`) or special YAML characters, and escape literal apostrophes by doubling them (`''`). Changie sorts fragments chronologically by `time`.

### 5. Skipping the Changelog Requirement
PRs that touch `mobile/`, `wear/`, or `common/` are required by [`Changelog Check`](.github/workflows/changelog-check.yaml) to include at least one `.changes/unreleased/*.yaml` fragment. Add one of these PR labels when no release note entry is appropriate:
- `skip-changelog` — Internal-only refactors, CI tweaks, or non-user-facing cleanup.
- `documentation` — Documentation-only changes.

---

## Pull Requests & CI

Every pull request targeting `master` runs two GitHub Actions workflows:
1. **Changelog Check (`changie`):** Validates `.changie.yaml`, confirms `version.properties` matches the latest batched release, verifies `CHANGELOG.md` is in sync, dry-runs `changie batch auto`, and checks for unreleased fragments on app changes.
2. **Android CI (`verify`):** Runs `:common:test`, builds both debug APKs (`:mobile:assembleDebug` and `:wear:assembleDebug`), and uploads the APKs as workflow artifacts for easy testing.

---

## Cutting a Release

- **Locally:** Run `./scripts/bump-version.sh` (defaults to `auto` SemVer from unreleased fragments, or pass `major|minor|patch|X.Y.Z`) to batch `.changes/unreleased/*.yaml` into `.changes/vX.Y.Z.md`, regenerate `CHANGELOG.md`, and bump `version.properties`.
- **Via GitHub Actions:** Trigger the **Prepare Release PR** workflow (`workflow_dispatch`) to run the batch and open a `release/vX.Y.Z` PR automatically.
- **Publishing:** Tagging and pushing `vX.Y.Z` runs the release workflow to verify tests, build & sign both APKs, extract release notes, and publish the GitHub Release with SHA-256 checksums.
