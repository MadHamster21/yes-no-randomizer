# Release 3.7 (28) — Phase 1: Unblock & Convert

Version **3.7 (versionCode 28)** completes the engineering, policy-copy, and ASO side of Phase 1 from [competitive-analysis-and-growth-plan.md](competitive-analysis-and-growth-plan.md). Build and sign a fresh Android App Bundle in Android Studio using the existing Play upload key before uploading to Play Console.

## Changes since 3.6 (27)

- **Settings dialog (all 18 locales):** Added a top-bar Settings button opening a scrollable Material 3 dialog with:
  - **Roll speed:** Quick (1.0 s), Classic (2.5 s, default), or Instant (immediate settle with landing feedback).
  - **Sound effects:** Subtle synthesized woody/ceramic landing click (`DiceSoundPlayer`, zero binary assets, respects device Silent/Vibrate ringer mode) with a persistent toggle.
  - **Send feedback:** Safe `mailto:sblashkov@gmail.com` shortcut with fallback toast when no email app is installed.
  - **Privacy policy:** Visible in-app link opening the published `privacy_policy.txt` URL, satisfying Google Play's User Data policy requirement.
  - **App version footer:** Displays the installed `versionName`.
- **Delight-triggered Google Play In-App Review:** Integrated `com.google.android.play:review` / `review-ktx` (`2.0.2`). Triggers Google Play's native rating dialog strictly *after* a roll settles once the user has been active across at least **3 distinct local days** and completed at least **10 rolls**, capped at once per `versionCode` and safely guarded against PiP/background/emulator failures.
- **Privacy policy updated for 13+ audience:** Updated [app/privacy_policy.txt](../app/privacy_policy.txt) to reflect the shift to a **13 and older** target audience (not directed to children under 13), new local preferences/review counters, and Google Play In-App Review handling.
- **Refreshed 18-locale Play Store ASO & graphics:** Updated [i18n.json](../store-assets/2026-09/localized/i18n.json) with high-intent decision-maker titles (e.g., `Yes or No: Decision Maker`), ad-free + 3D-swipe short/full descriptions, accurate offline-core + optional Wi-Fi Google Translate disclosures, and re-rendered/validated all 162 localized PNGs via `prepare.mjs`, `render.mjs`, and `package.py`.
- **Dependencies:** Upgraded AGP to `9.5.3` and added Play In-App Review `2.0.2`.

## Play Console release notes

Copy the entire contents of [release-notes-3.7.xml](../store-assets/2026-11/release-notes-3.7.xml) into Play Console's release notes field. It uses the accepted 18-locale fragment format (no outer root or XML declaration), with every block under 500 Unicode characters. It also informs existing users about the updated 13+ target audience per Google Play guidance.

## Manual Play Console & release steps

1. **Format check (optional while Android Studio is open):** CLI `format.bat` cannot run while Android Studio holds its single-instance lock; run **Code → Reformat Code** in Android Studio on the newly added/modified Kotlin files before signing if needed.
2. **Build & sign AAB:** In Android Studio, generate a signed release Android App Bundle (`versionName = "3.7"`, `versionCode = 28`) using the existing Play upload key.
3. **Verify live Privacy Policy URL:** Confirm `https://raw.githubusercontent.com/MadHamster21/yes-no-randomizer/refs/heads/main/app/privacy_policy.txt` shows the updated 13+ policy after pushing to `main`.
4. **Update Target Audience (13+):** In Play Console → **Policy and programs → App content → Target audience and content**, uncheck ages under 13 (`6–8`, `9–12`) and select **13–15, 16–17, 18 and over** (or **13+**). Keep **IARC Content rating** at *Everyone* (wholesome utility).
5. **Complete Data Safety & v27 Email clarification:** In Play Console → **App content → Data safety**, apply the documented ML Kit technical telemetry declarations from [play-console-data-safety-answers.txt](play-console-data-safety-answers.txt) (and ensure the unresolved v27 Email Address finding is clarified with Play review—do not falsely declare email collection). Note that Google Play In-App Review is handled directly by Google Play infrastructure.
6. **Upload refreshed 18-locale store listing:** Open [store-assets/2026-09/localized/index.html](../store-assets/2026-09/localized/index.html) in Chrome/Edge to copy each locale's updated **App name**, **Short description**, **Full description**, and upload the refreshed feature graphic and phone/tablet screenshots.
7. **Create release 3.7 (28) & submit:** Upload the signed AAB, paste [release-notes-3.7.xml](../store-assets/2026-11/release-notes-3.7.xml), and submit all changes together via **Publishing overview → Send changes for review**.

## Verification (November 28, 2026)

- **Unit tests & release build:** `testDebugUnitTest`, `lintRelease` (0 errors), `assembleRelease` (R8 minified + resource shrunk), `assembleDebug`, and `assembleDebugAndroidTest` all passed.
- **Full emulator suite (`emulator-5554`, API 37):** `OK (59 tests)` across all 18 non-capture test classes, including the new `SettingsDialogTest`, `AdaptiveLayoutTest`, `EdgeToEdgeTest`, `DiceConfigurationTest`, `DiceGestureTest`, `DiceLifecycleTest`, `PictureInPictureTest`, and ML Kit translation tests.
- **5-viewport layout verification (`scripts/verify-layouts.py`):** `compact-portrait`, `compact-landscape`, `phone`, `tablet-portrait`, and `tablet-landscape` all passed; visually reviewed `build/layout-checks/phone.png` and `tablet-landscape.png`.
- **18-locale Play Store kit:** `prepare.mjs`, `render.mjs`, `render.mjs --tablet`, and `package.py` validated all 18 localized listings, 162 opaque PNGs, text-fit bounds, and ZIP integrity.
- **Release notes XML:** Validated strict UTF-8, exact 18-locale tag order matching 3.6, no XML declaration/outer root, and block lengths `115..369` characters (all `<= 500`).
- **Formatting note:** Android Studio was open during this session (`Only one instance of Studio can be run at a time`), so CLI `format.bat` could not acquire the Studio instance lock; code matches the project's 2-space Kotlin style and can be formatted in-IDE via **Code → Reformat Code** before signing.
