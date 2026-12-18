# BakiBox · Capacitor Android project

The Android-ready app is in this repository. Web app files are under `www/` (`index.html`, `manifest.json`, `assets/`, `uploads/`). The Android platform source is in `android/`. Launcher and splash resources are derived from `Untitled Design_2.jpg` and stored under `native-assets/android/res/` for reproducible syncs.

## Recent app behavior

- Two independent bilingual ledgers—**বাকি নেই / Baki Nei** and **বাকি দেই / Baki Dei**—are switchable from the header and Settings. Customers, transactions, balances, and WhatsApp message-language defaults remain profile-specific.
- A one-time three-step setup requests notification permission immediately in Step 1, chooses the interface/message default language, and selects the active profile. Internal recovery is automatic; creating a shared copy is optional. Completion is stored with recovery data; **Clear all app data** explicitly resets it.
- Saving a Give/Receive transaction opens an opt-in share sheet with an editable Bangla or English summary, including transaction amount, lifetime totals, remaining balance, and Dhaka timestamp. Amounts, dates, and times use English digits and there is no greeting. WhatsApp is prefilled; the customer still taps Send in WhatsApp. SMS and copy are fallbacks.
- The optional Android home-screen widget displays the active bilingual profile, current balance, and latest transaction; it refreshes after saves, switches, and restores.
- Permission controls are rechecked when Settings opens and after Android settings/focus changes. Manager and notification-enable controls are hidden when their permissions are already ready.
- Android writes `bakibox-recovery.json` automatically to app-internal storage after changes. **Allow / Save Backup** uses Android’s create-document picker to save a shared copy—BakiBox supplies the filename and does not ask the user to create a folder. **Find existing backup** lets the user select a previous file; restoration is confirmed before loading, and declining preserves it. No cloud upload is configured.
- The shared file survives uninstall, but Android revokes its URI grant. After reinstall, the user must select the existing file again with **Find existing backup**; automatic scanning resumes after that access is re-granted. Local internal recovery needs no permission but is deleted on uninstall.
- Settings branding states Made by SMRZ Ltd. and shows the support email and handle. Full JSON/CSV/import buttons and the Install card were removed from Settings; filtered report CSV/JSON exports remain in Reports.

## Push to GitHub and get an APK

Create an empty GitHub repository, then from this folder run (replace the URL):

```sh
git init
git add .
git commit -m "Update BakiBox Android app"
git branch -M main
git remote add origin https://github.com/USERNAME/REPOSITORY.git
git push -u origin main
```

The `Build BakiBox Android APK` workflow runs on pushes to `main` and `v*` tags. On GitHub, open **Actions → Build BakiBox Android APK → latest run → Artifacts → BakiBox-Android-APK → Download**. Unzip it and install `BakiBox-debug.apk` on an Android device (allow installs from that source if asked).

For a tagged release and Release-page assets:

```sh
git tag v1.0.0
git push origin v1.0.0
```

The release includes a debug APK (debug-signed and installable) plus `BakiBox-release-unsigned.apk`. A production release APK must be signed with your own private keystore; no private signing key is included.

## Local Capacitor commands

Requires Node 22+, Java 21, and Android SDK/command-line tools for a local APK build. Android Studio is not needed for the GitHub Actions build.

```sh
npm ci
npx cap sync android
node scripts/apply-android-icons.mjs
cd android
./gradlew assembleDebug
```

If regenerating the Android platform from scratch, run `npx cap add android` before `npx cap sync android`.

## Browser data migration

Browser/PWA and Android WebView use different storage origins. Existing records remain untouched in the old browser profile. Android active data is stored in local app storage and automatically mirrored to the internal recovery file; user-authorized SAF saves provide an uninstall-surviving shared copy. Legacy single-ledger data and older recovery files migrate into **Baki Dei**; the other profile starts empty.

## Native bridge

`www/capacitor-bridge.js` connects to Capacitor Preferences, Local Notifications, the `BakiBoxStoragePlugin` internal/SAF backup bridge, and widget updates. The web app exposes `window.BakiBoxAdapters` and accepts optional `window.BakiBoxNative` integrations for permissions, storage, notifications, messaging, and contacts. Android keeps the system status bar visible; the project uses no fullscreen/immersive flag or API.
