# F-Droid & Open-Source Store Submission Guide 📱🏪

This guide details how **AnyPods Pro** (`me.anypods.app`) is configured for open-source stores including **IzzyOnDroid**, **Official F-Droid**, and **Obtainium**.

> [!IMPORTANT]
> Simply having `metadata/me.anypods.app.yml` inside this GitHub repo does **not** automatically list the app in F-Droid or IzzyOnDroid. You must submit an inclusion request/merge request using the links below.

---

## 🚀 1. IzzyOnDroid (Fastest F-Droid Store Showcase, ~24–48 Hours)

[IzzyOnDroid](https://apt.izzysoft.de/fdroid/) is the largest F-Droid-compatible repository (used by **F-Droid**, **Neo Store**, and **Droid-ify**). IzzyOnDroid moved its issue tracker from GitLab to **Codeberg**.

Our CI workflow publishes a store-compliant **`AnyPods-fdroid-v*.apk`** asset on every GitHub Release with:
- Zero `REQUEST_INSTALL_PACKAGES` permission (no self-updater bypassing the store)
- `dependenciesInfo { includeInApk = false }` (no proprietary Google signing metadata block)
- `fastlane/metadata/android/en-US/` screenshots, 512×512 icon, and changelogs

### Submission Steps:
1. Sign in to Codeberg (free account) and open a new issue at **[Codeberg IzzyOnDroid Issue Tracker (`repodata`)](https://codeberg.org/IzzyOnDroid/repodata/issues)** → click **New issue** (`/IzzyOnDroid/repodata/issues/new/choose`).
2. Title:
   ```text
   Inclusion Request: AnyPods Pro (me.anypods.app)
   ```
3. Paste:
   ```markdown
   ### Application Name
   AnyPods Pro

   ### Package Name
   me.anypods.app

   ### Repository URL
   https://github.com/SHAURYASANYAL3/anypods

   ### License
   GPL-3.0-or-later

   ### Release Asset / Flavor
   Please pick the `AnyPods-fdroid-v*.apk` (or `AnyPods-fdroid.apk`) asset from GitHub Releases — built from the `fdroid` flavor with `REQUEST_INSTALL_PACKAGES` removed and `dependenciesInfo` disabled.

   ### Fastlane Metadata
   Configured at `fastlane/metadata/android/en-US/` (short description <= 80 chars, full description, changelogs, icon, 5 screenshots).

   ### Summary
   Universal AirPods features, studio acoustics & precision radar on Android.
   ```

---

## 🏛️ 2. Official F-Droid (`f-droid.org`)

To list **AnyPods Pro** in the official F-Droid repository (compiled from source on F-Droid build servers):

1. Fork **[gitlab.com/fdroid/fdroiddata](https://gitlab.com/fdroid/fdroiddata)** on GitLab.
2. Copy [`metadata/me.anypods.app.yml`](file:///D:/anypods/metadata/me.anypods.app.yml) from this repo into `metadata/me.anypods.app.yml` in your `fdroiddata` fork.
   - Uses the `fdroid` Gradle flavor (`assembleFdroidRelease`)
   - Removes repo `.jks`/`.keystore` files before building (`rm:`) so F-Droid signs cleanly
   - Includes `dependenciesInfo { includeInApk = false }`
3. Commit and open a Merge Request at **[gitlab.com/fdroid/fdroiddata/-/merge_requests/new](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/new)** (or file an RFP at **[gitlab.com/fdroid/rfp](https://gitlab.com/fdroid/rfp)**).

---

## ⚡ 3. Obtainium (Live 1-Click Install Right Now)

Users can install and auto-update directly from GitHub Releases today with **[Obtainium](https://github.com/ImranR98/Obtainium)**:

```text
https://api.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/SHAURYASANYAL3/anypods
```
