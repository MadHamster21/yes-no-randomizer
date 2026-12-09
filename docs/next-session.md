# Next session

Originally saved October 23, 2026. Updated December 8 for Phase 2 / release 3.8 (29).

## Active work — Phase 2 (`3.8` / versionCode `29`)

`v3.7` (`aa461c5`) is tagged on `origin` and submitted to Google Play Publishing review. `main` is bumped to **3.8 (29)** for Phase 2:

- **Completed — Phase 2.1 (Home Screen Widget, Quick Settings Tile & Global Sync):**
  - Resizable 4-tier native animated **Home Screen Widget** (`1×1` Compact, `1×2` Single-Row, `2×2` Standard default, `4×2` Wide) using `<ViewFlipper>` (`260 ms` in / `180 ms` out matching `PinnedAnswer` without ellipses, even across repeated identical outcomes), WCAG AA Light/Dark contrast, `48dp` touch targets, 18-locale sync, floating home-screen question overlay (`WidgetQuestionActivity`), and background sound + `USAGE_NOTIFICATION` haptics (`VIBRATE`).
  - Adaptive **Quick Settings Tile** (`DecisionTileService`) supporting both `1×1` compact/top-shelf mode (3D `1-2-3` die icon when idle, dynamic `YES/NO + #N` bitmap icon once rolled) and `1×2` wide mode (synced single-line question + `Yes · No` tally), with long-press opening `MainActivity`.
  - **Real-time global per-mode sync + In-App Tally (`#Total · Yes · No` + `Reset`)** across Main App (including live `OnSharedPreferenceChangeListener` sync when pulling Quick Settings over the open app), Floating PiP, Home Screen Widgets, and Quick Settings Tile, surviving app kills and phone restarts until manually reset.
  - **Add home screen widget** button in Settings (`AppWidgetManager.requestPinAppWidget` with fallback toast) across all 18 locales, and updated [app/privacy_policy.txt](../app/privacy_policy.txt) to match `HEAD`.
- **Completed — Phase 2.2 (Custom 6-Face 3D Die):**
  - Top-bar **Die mode** chip (`DieModeButton` / `DieModeDialog`) between Settings and Language Picker (0 extra vertical height), localized across all 18 languages.
  - Built-in presets (**Yes / No**, **Yes / No / Maybe**, right-handed **1–6 Die** where opposite faces sum to 7) plus user-created **Custom Dice** (`2–6` text/emoji options, create/edit/select/delete, pure-Kotlin local persistence with zero added SDK dependencies).
  - Exact `1×–5×` per-option weights for rolls across App, Floating PiP, Home Screen Widgets, and Quick Settings Tile, paired with proportional 6-face 3D OpenGL cube mapping (guaranteeing every option appears on at least 1 physical cube face, opposite-face pairing to minimize same-color edge adjacency, 6-slot Light/Dark WCAG AA palette, and balanced 1-or-2-line face text fitting).
  - Isolated per-preset tallies and global active-mode sync across the 3D cube, Floating PiP, all 4 Home Screen Widget tiers, and `1×1`/`1×2` Quick Settings Tiles.
- **Completed — Phase 2.3 (Decision History, Roll Stats & Shareable Result Cards):**
  - The app keeps the latest 20 completed rolls across all surfaces and up to 20 independently pinned favorites. Each entry stores its timestamp, original question, die, outcome, and roll method.
  - History can re-roll a question with its existing preset, show random-roll counts and streaks for the selected die, and share a square PNG card through Android. Clear history removes recent entries and favorites. See [Decision history](app-quality.md#decision-history-and-result-cards).
- **Completed — Phase 2.4 (Shake to Roll):** Opt in through Settings and choose Low, Medium, or High sensitivity. A deliberate shake triggers a weighted roll on the active die and uses the same feedback, tally, and history as the other random actions. The foreground die screen handles motion on-device. See [Shake to roll](app-quality.md#shake-to-roll).

The Phase 2 release handoff is in [release-3.8.md](release-3.8.md). Phase 3 remains in the [growth roadmap](competitive-analysis-and-growth-plan.md#6-recommended-solo-dev-roadmap-30--1000-active-devices).

## Earlier release — 3.7 (28) (tagged `v3.7`, in Google Play review)

Phase 1 from [competitive-analysis-and-growth-plan.md](competitive-analysis-and-growth-plan.md) is implemented on `main` and bumped to **3.7 (28)**, building on **3.6 (27)** (which was approved and rolled out to **100% production**). See [release-3.7.md](release-3.7.md) for the complete changelog, verification summary, and Play Console checklist.

Summary of what is ready for manual Play Console submission:

- In-app **Settings** dialog (roll speed ordered Instant / Quick / Classic, stable `SoundPool` landing click toggle that also silences in-app UI clicks when off, persistent Haptic feedback toggle, question translation toggle moved out of the language picker, feedback mailto shortcut, visible **Privacy policy** link, **More apps by Marser Labs** link, and `Version · Marser Labs` footer) localized across all 18 languages, plus Android 12+ native zero-delay Marser Labs splash branding.
- Delight-triggered **Google Play In-App Review API** (`3+` active days, `10+` completed rolls, max once per `versionCode`, minimum `30`-day cooldown across upgrades; Play itself never prompts users who already reviewed).
- Published the 13+ Privacy Policy at `https://yesno.apps.marserlabs.com/privacy` (mirrored in [app/privacy_policy.txt](../app/privacy_policy.txt)) and switched in-app feedback/privacy links to **Marser Labs** (`support@marserlabs.com`, `privacy@marserlabs.com`).
- Refreshed 18-locale ASO copy, titles (e.g., `Yes or No: Decision Maker`), and re-rendered/validated 162 store graphics in [store-assets/2026-09/localized/index.html](../store-assets/2026-09/localized/index.html).
- 18-locale release notes in [release-notes-3.7.xml](../store-assets/2026-11/release-notes-3.7.xml).

After 3.7 (28) is live, proceed to **Phase 2** in [competitive-analysis-and-growth-plan.md](competitive-analysis-and-growth-plan.md) (Glance Home Screen Widget, Quick Settings Tile, Custom 6-Face Die, local Decision History + Fairness Stats, Shareable Result Card, Shake-to-Roll).

## Earlier 3.6 (27) release notes (resolved — live at 100% production)

The previous release bundle is 3.5 (26). The user authorized the next version on
November 22; the current version is **3.6 (27)**. The release includes automatic
selection from the full system language preference list, regional matching,
preserved manual language choices, and updated build dependencies. The app now
compiles against SDK 37.1 as required by the updated Compose libraries.

Publication status as of November 23: the owner reports that version 27 was
rejected for Data safety, specifically an undeclared Email Address finding. The
older release remains available according to Google's email. Data safety was
set to no collection/sharing, which does not cover ML Kit's documented metrics.
The specific email transmission has not been identified; no network-payload
audit or appeal has been completed. See [data-safety-review.txt](data-safety-review.txt).
The proposed policy at `app/privacy_policy.proposed.txt` is a marked review draft;
the existing policy has not been replaced or published. The live policy URL was
verified to be the raw GitHub URL for `app/privacy_policy.txt` on main. The owner
confirmed ages 6-8, 9-12, 13-15 and 16-17, no Teacher Approved participation, and
handling then deleting support emails. Exact worksheet and publication steps are
in [play-console-data-safety-answers.txt](play-console-data-safety-answers.txt).
Email evidence and SDK-sharing classification still need clarification; Families
eligibility is not certified. A visible in-app Privacy Policy entry is also
required and was not found. Keep version 3.6 (27) while this review is in progress;
adding the missing UI entry will require a newly versioned bundle.

Copy the entire
[18-language release notes file](../store-assets/2026-11/release-notes-3.6.xml)
into Play Console. It uses the accepted locale-tag fragment format, with no outer
root or XML declaration; all blocks fit within 500 characters. Build and sign a
fresh AAB in Android Studio using the existing Play upload key.

Release preparation checks passed: Android Studio formatting, the minified
unsigned release APK build, and release lint (zero errors, ten existing warnings).
The built APK declares version 3.6, code 27. All 18 UTF-8 release-note blocks were
checked for exact locale order, Play Console fragment formatting, and the
500-character limit; the longest is 379 characters including surrounding newlines.

The previous release's changes and handoff remain in
[release-3.5.md](release-3.5.md).

1. **Decide! button typography — implemented October 24.** Replaced the 14 sp
   small-button label with Material medium sizing: 16 sp text, 24 sp line height,
   a 56 dp minimum button height, and 16 dp vertical padding. The button can grow
   with accessibility text instead of clipping it. Details are in
   [app-quality.md](app-quality.md#decide-button-typography).
2. **Touch and swipe dice rotation — implemented October 24.** Agreed on direct
   manipulation, bounded momentum, catching and redirecting, upright settling,
   and matching floating answers. The user explicitly wants to be able to
   "cheat": gesture motion determines the result; Decide! stays random. Details
   and validation are in [dice-gestures.md](dice-gestures.md).

## Earlier session context

- Translation fixes and controls are committed and pushed through `1a564c9`.
- Version was kept at **3.4 (25)** during that work at the user's request.
- The separate **Yes/No (Test)** installation on the connected phone contains
  the working optimized build. The Play-installed app and its data were preserved.
- Verification: 14 unit tests and 23 targeted phone tests passed; optimized
  translation and the final controls were also reviewed directly on the phone.
- Details of the completed work are in [question-translation.md](question-translation.md).
