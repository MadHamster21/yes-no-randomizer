# Release 3.7 (28) — Phase 1: Unblock & Convert

Version **3.7 (versionCode 28)** completes the engineering, policy-copy, and ASO side of Phase 1 from [competitive-analysis-and-growth-plan.md](competitive-analysis-and-growth-plan.md), following the **3.6 (27)** release that is live at 100% production. Build and sign a fresh Android App Bundle in Android Studio using the existing Play upload key before uploading to Play Console.

## Changes since 3.6 (27)

- **Settings dialog (all 18 locales):** Added a top-bar Settings button opening a scrollable Material 3 dialog with:
  - **Roll speed:** Ordered monotonically from fastest to slowest — **Instant** (immediate settle with landing feedback), **Quick** (1.0 s), or **Classic** (2.5 s, default).
  - **Sound effects:** Crisp single wooden/ceramic landing click (`SoundPool` + preloaded `res/raw/dice_land.wav`, honors device Silent/Vibrate ringer mode) that plays strictly when the die settles, with a persistent toggle. Tapping **Decide!** always suppresses Compose's interaction click sound (`SoundEffectOnInteraction(enabled = false)`), and turning **Sound effects** off also silences Compose button/dialog interaction clicks across the entire app.
  - **Haptic feedback:** Crisp landing vibration (`CONFIRM` on API 30+, `CONTEXT_CLICK` on API 24–29) that fires strictly when the die settles, with a persistent on/off toggle in Settings (also suppressing Compose `LocalHapticFeedback` when turned off).
  - **Translate questions with Google Translate:** Moved the persistent on-device question-translation toggle from the language picker into Settings, and updated the 18-locale download-consent copy (`translation_download_consent`) to point to Settings.
  - **Send feedback:** Safe `mailto:support@marserlabs.com` shortcut with fallback toast when no email app is installed.
  - **Privacy policy:** Visible in-app link opening `https://yesno.apps.marserlabs.com/privacy`, satisfying Google Play's User Data policy requirement.
  - **More apps by Marser Labs:** Localized link opening `https://apps.marserlabs.com/` with fallback toast.
  - **App version & studio footer:** Displays `Version <versionName> · Marser Labs`.
- **Android 12+ zero-delay splash branding:** Added native `windowSplashScreenBackground` (matching light/dark themes) and vector `windowSplashScreenBrandingImage` (`drawable-v31/splash_branding_marser_labs.xml`) featuring the Marser Labs emblem and wordmark with zero added launch delay.
- **Delight-triggered Google Play In-App Review:** Integrated `com.google.android.play:review` / `review-ktx` (`2.0.2`). Triggers Google Play's native rating flow strictly *after* a roll settles once the user has been active across at least **3 distinct local days** and completed at least **10 rolls**, capped at once per `versionCode` with at least a **30-day** local cooldown across upgrades and safely guarded against PiP/background/emulator failures. Google Play itself suppresses the dialog server-side for users who have already reviewed the app.
- **Privacy policy updated for 13+ audience & Marser Labs:** Published at `https://yesno.apps.marserlabs.com/privacy` and mirrored in [app/privacy_policy.txt](../app/privacy_policy.txt) to reflect **Marser Labs (Sergey Blashkov)** (`privacy@marserlabs.com` / `support@marserlabs.com`), the shift to a **13 and older** target audience (not directed to children under 13), new local preferences/review counters, and Google Play In-App Review handling.
- **Refreshed 18-locale Play Store ASO & graphics:** Updated [i18n.json](../store-assets/2026-09/localized/i18n.json) with high-intent decision-maker titles (e.g., `Yes or No: Decision Maker`), ad-free + 3D-swipe short/full descriptions, accurate offline-core + optional Wi-Fi Google Translate disclosures, and re-rendered/validated all 162 localized PNGs via `prepare.mjs`, `render.mjs`, and `package.py`.
- **Dependencies:** Upgraded AGP to `9.5.3` and added Play In-App Review `2.0.2`.

## Play Console release notes

Copy the entire contents of [release-notes-3.7.xml](../store-assets/2026-11/release-notes-3.7.xml) into Play Console's release notes field. It uses the accepted 18-locale fragment format (no outer root or XML declaration), with every block under 500 Unicode characters. It also informs existing users about the updated 13+ target audience per Google Play guidance.

## Manual Play Console & release steps

1. **Format check (optional while Android Studio is open):** CLI `format.bat` cannot run while Android Studio holds its single-instance lock; run **Code → Reformat Code** in Android Studio on `SettingsDialog.kt` before signing if needed.
2. **Build & sign AAB:** In Android Studio, generate a signed release Android App Bundle (`versionName = "3.7"`, `versionCode = 28`) using the existing Play upload key.
3. **Update Developer profile & Privacy Policy URL:** In Play Console → **Developer page / Store settings**, set Developer name to **Marser Labs**, Public developer email to `support@marserlabs.com`, and Developer website to `https://marserlabs.com`. Under **App content → Privacy policy**, set the URL to `https://yesno.apps.marserlabs.com/privacy` (verified live `200 OK` over Let's Encrypt HTTPS).
4. **Update Target Audience (13+):** In Play Console → **Policy and programs → App content → Target audience and content**, uncheck ages under 13 (`6–8`, `9–12`) and select **13–15, 16–17, 18 and over** (or **13+**). Keep **IARC Content rating** at *Everyone* (wholesome utility).
5. **Review Data Safety (if prompted):** Since 3.6 (27) is already approved and live at 100% production, confirm Data Safety remains accurate for 3.7 (no new personal data collected; Google Play In-App Review is handled directly by Google Play infrastructure).
6. **Upload refreshed 18-locale store listing:** Open [store-assets/2026-09/localized/index.html](../store-assets/2026-09/localized/index.html) in Chrome/Edge to copy each locale's updated **App name**, **Short description**, **Full description**, and upload the refreshed feature graphic and phone/tablet screenshots.
7. **Create release 3.7 (28) & submit:** Upload the signed AAB, paste [release-notes-3.7.xml](../store-assets/2026-11/release-notes-3.7.xml), and submit all changes together via **Publishing overview → Send changes for review**.

## Verification (November 28, 2026)

- **Unit tests & release build:** `testDebugUnitTest`, `lintRelease` (0 errors), `assembleRelease` (R8 minified + resource shrunk), `assembleDebug`, and `assembleDebugAndroidTest` all passed.
- **Full emulator suite (`emulator-5554`, API 37):** `OK (59 tests)` across all 18 non-capture test classes, including the updated `SettingsDialogTest` (monotonic roll speed order, SoundPool toggle, translation toggle moved out of language picker and into Settings, Privacy Policy & feedback intents), `AdaptiveLayoutTest`, `EdgeToEdgeTest`, `DiceConfigurationTest`, `DiceGestureTest`, `DiceLifecycleTest`, `PictureInPictureTest`, and ML Kit translation tests.
- **Live audio & haptic verification (`emulator-5554`):** Verified via `dumpsys media.audio_flinger` and `dumpsys vibrator_manager` with Android Touch sounds enabled that: (a) with Sound ON, tapping **Decide!** triggers no tap click and `SoundPool` + `CONFIRM` haptic fire together on settle (`4410/4410` frames, 0 underruns); and (b) with Sound OFF and Haptics OFF, tapping Settings, dialog controls, and rolling **Decide!** produce zero audio tracks and zero vibrations.
- **5-viewport layout verification (`scripts/verify-layouts.py`):** `compact-portrait`, `compact-landscape`, `phone`, `tablet-portrait`, and `tablet-landscape` all passed.
- **18-locale Play Store kit:** `prepare.mjs`, `render.mjs`, `render.mjs --tablet`, and `package.py` validated all 18 localized listings, 162 opaque PNGs, text-fit bounds, and ZIP integrity.
- **Release notes XML:** Validated strict UTF-8, exact 18-locale tag order matching 3.6, no XML declaration/outer root, and all blocks strictly `<= 500` characters.
- **Formatting note:** Android Studio was open during this session (`Only one instance of Studio can be run at a time`), so CLI `format.bat` could not acquire the Studio instance lock; code matches the project's 2-space Kotlin style and can be formatted in-IDE via **Code → Reformat Code** before signing.
