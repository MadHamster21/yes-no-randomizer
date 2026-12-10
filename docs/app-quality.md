# App quality and release verification

Reviewed against Google's [August 2026 app quality announcement](https://android-developers.googleblog.com/2026/08/app-quality-memory-optimization-secure-onboarding.html).

## Applicability

- Memory and DEX requirements start in February 2027. The [technical requirements](https://support.google.com/googleplay/android-developer/answer/17492799) assess memory by process state and RAM tier. DEX thresholds require at least 25% shrinking, optimization, and obfuscation for apps with more than 10 MB of DEX code.
- Zero-Tap Sign-In starts in April 2027 for apps with sign-in. This project has no accounts or authentication, so Restore Credentials does not apply. If accounts are introduced, revisit that requirement.
- The app keeps the current question, recorded answer and tally across launches.
  Roll speed, sound, haptics, translation settings and review-prompt counters
  also persist. Android 13 and later manages the per-app language. Earlier
  versions use an app preference. Eligible preferences participate in
  [Android Auto Backup](https://developer.android.com/identity/data/autobackup).

## Implementation

- Release builds enable R8 and resource shrinking using the optimizing default rules. The full-mode keep-rule compatibility opt-out has been removed. Keep project rules narrow; do not add package-wide keep rules or disable shrinking, optimization, or obfuscation to silence failures. See [Android's R8 guidance](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization).
- Compose compilation uses the Kotlin Compose compiler Gradle plugin. The legacy compiler artifact is no longer an app runtime dependency.
- Language splitting is disabled because the offline picker can select any translation, including a restored preference that differs from the device language. ABI and density splitting retain their defaults. This small translation set does not need a download library; see [Android's guidance for in-app language pickers](https://developer.android.com/guide/app-bundle/configure-base).
- The dice uses render-on-demand through a `TextureView`, so its OpenGL output scales with the app window. A dedicated GL thread resumes at lifecycle start and releases its EGL context and surface at stop. Surface recreation rebuilds the cube and texture; composition disposal also stops the worker after texture cleanup. See [TextureView](https://developer.android.com/reference/android/view/TextureView) and [EGL14](https://developer.android.com/reference/android/opengl/EGL14).
- Rotation updates run on the GL thread. Color changes are applied during drawing, when an EGL context is current, and unchanged colors do not regenerate the texture. The renderer reuses its matrix buffer and deletes shader objects after linking.
- The existing 512 x 512 ARGB texture upload uses a temporary bitmap (1 MiB of pixel data), recycled after upload, including when upload throws. This is not a measurement of total graphics or process memory.

## Before publishing

1. Use the Gradle wrapper with a compatible JDK (the Android Studio bundled JDK is suitable):

   ```powershell
   .\gradlew.bat test lintRelease bundleRelease
   ```

   The bundle is `app/build/outputs/bundle/release/app-release.aab`. Retain `app/build/outputs/mapping/release/` with the release artifacts for crash retracing and optimization review. This repository does not configure release signing.

2. Test a signed, optimized release on a device. Check cold launch, repeated rolls, background/foreground transitions while idle and during a roll, screen locking, rotation, theme changes, and language changes. Verify that the cube returns with readable faces, the result still matches the roll, and the button becomes enabled after animation.

   With an API 26+ device attached, run `./gradlew connectedDebugAndroidTest`. `DiceLifecycleTest` samples the GL surface to check that a textured cube renders after repeated stop/start transitions. This debug regression test supplements the optimized release smoke test.

3. Profile on a lower-RAM device and a representative modern device. Compare cold launch, repeated rolls, and repeated background/foreground cycles using Android Studio's Memory Profiler. Look for retained activities, bitmap allocations, and growing native/graphics memory. Capture snapshots while visible and after pressing Home:

   ```text
   adb shell dumpsys meminfo com.sblashkov.yesnorandomizer
   adb shell input keyevent KEYCODE_HOME
   adb shell dumpsys meminfo com.sblashkov.yesnorandomizer
   ```

   Allow the app to settle after each transition. A local snapshot is diagnostic; it does not establish compliance with Play's rolling percentile metrics.

4. Test cloud restore and device transfer with a non-default language selected. Confirm the first launch uses the saved language on Android 12 and earlier and Android 13+.

5. After uploading the signed AAB, inspect its DEX optimization percentages and split delivery in App Bundle Explorer. In Android vitals, review anonymous RSS + swap, bitmap memory, and out-of-memory terminations by RAM tier and app state. Enabling R8 alone does not prove the uploaded artifact meets the thresholds.

## Shared decisions in 3.8

| Surface | Roll | Question and tally |
| --- | --- | --- |
| App | Decide picks randomly. A swipe settles according to its momentum. | Edit or translate the question. Tap the total or a count chip to open Roll tally. |
| Floating answer | New Answer picks a random result immediately. | Displays the current question and answer. Rolls count toward the shared tally. |
| Widget | Tap the answer in any size. Larger layouts also have a Decide button. | The compact layout shows the roll number. Tap the total on medium and wide widgets to open Roll tally. Taller wide widgets also show the option chips. |
| Quick Settings | Tap the tile for a random result. Long-press to open Roll tally, then tap Open app to launch the app. | Android controls the tile layout. The app supplies a result icon, question or preset label, and a short total. Android 7–9 receives the result and total in one label. |

The starting die face is available to float before any roll. The widget and
tile stay in their idle states until a roll is recorded. The roll-speed setting
controls button animations. Swipe speed determines gesture momentum.

Count chips follow the preset's order and use the same colors as its faces.
Yes/No and Yes/No/Maybe use labels in the app summary. Other presets use
numbered markers. The shared Roll tally sheet shows each full name and count,
including zero counts and a separate total for options removed from a preset.
Reset tally asks for confirmation before clearing the displayed die's counts.
History keeps its entries and has its own controls.

## Decision history and result cards

Open **History** beneath the die to see the full screen. **Recent** retains the
last 20 completed rolls across the app, floating answer, widget, and Quick
Settings. Each entry records the original question, die, outcome, timestamp,
and whether the roll was a random button or external roll, a shake, or a swipe.
An app roll captures the question when it starts and adds the entry when it
settles. The first-launch preview creates no history entry.

Tap a roll’s star to add or remove a favorite. Favorites keeps up to 20
saved entries even after they leave the recent list. The roll’s menu has
**Roll this question again** and **Share result card**. Roll again restores the
original question and uses the current weights and options of its saved preset
if the preset still exists.
Historical custom labels keep their original wording after preset edits.
**Roll stats** shows counts and the current streak for random rolls of the
active die within the recent list. Results from different dice or swipe rolls
remain visible in History. The toolbar’s **Clear history** action deletes the
recent list and favorites. The main screen's **Reset** independently clears the
active tally.

Share creates a 1080 × 1080 PNG with the original question, outcome, and
`yesno.apps.marserlabs.com` footer. The share icon next to the main result opens
the same share sheet for the currently displayed completed roll. It uses the
question attached to that roll, including after the input is edited. The card
uses the app’s 3D renderer with the main die’s current pose and theme. Cards
shared from History use the recorded face and the available preset. If a preset
or option has been deleted, the original result appears with neutral side faces.
When the matching history entry is unavailable, the card contains the answer
alone. If offscreen rendering is unavailable, the card shows the result as text.
Android's share sheet lets the user choose
where to send it. The app generates the image in private cache and grants the
chosen destination read access through a content URI. Decision history and
favorites are excluded from Android cloud backup and device transfer.

## Shake to roll

On devices with an accelerometer, **Settings → Shake to roll** enables a new
random roll when the user shakes the device back and forth. Medium is the
initial sensitivity. Low requires stronger motion and High responds to gentler
motion. A shake uses the current die, weights, speed, and landing feedback.
History labels it as a shake and includes its outcome in random-roll stats.

The app listens while the die screen has window focus and the activity is
resumed. A dialog, keyboard, PiP, or leaving the app pauses listening. The
detector estimates gravity, requires opposing movements in a short window,
and waits for a cooldown and a quiet pause before reacting again. It skips
additional rolls while one is in progress. Sensor samples are handled in
memory on the device. [Android motion sensors](https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion)

## UI and accessibility observations (3.8 review)

- In the main app, roll once to reveal **Reset**. Its row reserves 36 dp of
  height and overrides Material's minimum component size to 36 dp, directly
  above **Float answer**. Large text also has to share one line with the tally.
  On the 360 × 640 dp Android 7 emulator the tally could be below the fold
  and required scrolling after a roll. A dedicated 48 dp target would give
  both actions more room. Compose can expand
  hit areas outside layout bounds, so the 36 dp figure describes the layout.
  [Decision layout](../app/src/main/java/com/sblashkov/yesnorandomizer/ui/DecisionLayout.kt)
  · [Android touch-target guidance](https://developer.android.com/develop/ui/compose/accessibility/api-defaults#minimum-touch-target-sizes)
- In the widget question editor, the clear icon is announced as **Reset**,
  the same word used to erase roll counts elsewhere. It clears the draft
  question, and the change takes effect upon saving. The card also exposes a
  click action with an empty handler. A descriptive clear label and omission of
  the inert accessibility action would distinguish the available controls.
  [Widget question editor](../app/src/main/java/com/sblashkov/yesnorandomizer/widget/WidgetQuestionActivity.kt)
- With a translated question displayed, the widget and tile show its text
  without the translation attribution or **Show original** available in the app.
  Someone reading only the widget cannot tell which wording they entered.
  [Widget](../app/src/main/java/com/sblashkov/yesnorandomizer/widget/DecisionAppWidgetProvider.kt)
  · [Tile](../app/src/main/java/com/sblashkov/yesnorandomizer/widget/DecisionTileService.kt)

## Settings and die editor

The main toolbar starts with the active die preset and ends with the Settings
button. Android's layout direction mirrors that order for Arabic. The preset
button opens a compact chooser. Adding or editing a die opens the die editor,
with Save in the toolbar when the draft is valid. Back asks before discarding
edits and returning to the chooser. The draft survives rotation or
activity recreation. Built-in faces can be reweighted and custom faces can be
renamed, added or removed.

Settings is a separate screen that includes **App language** and the question
translation toggle. Android's back stack restores the Settings or editor
destination after activity recreation. The question, active die and recorded
results are shared across these screens, and a roll can finish while Settings
is open.

### Recent screen UX review

Reviewed the main result, History, Favorites, Settings, app language picker,
preset chooser, and die editor on the API 37 emulator. The profiles were
360 × 640 dp in light English, 360 × 640 dp in dark German at 150% text size,
and 960 × 600 dp in dark Arabic. The Recent and Favorites lists now leave a
fixed 8 dp gap between the tab divider and the scrolling content. The star and
menu swap sides correctly in Arabic.

The findings below describe the screens before the accessibility and palette
follow-up.

- **Light theme contrast.** Small action labels and headings used `#3B82F6`,
  which measures 3.68:1 against white and about 2.8:1 against the light History
  card. White **Decide!** text on the same blue also measures 3.68:1. A darker
  blue for interface text and button backgrounds would improve readability
  while preserving the die’s palette. [WCAG minimum contrast](https://www.w3.org/WAI/WCAG21/Understanding/contrast-minimum.html)
- **Large text on a compact phone.** In German at 150%, the tally truncates
  next to **Reset** and both **Float answer** and **Share** move below the fold.
  Scroll reaches them. The tally also shares its fixed 36 dp row with Reset,
  as noted in the 3.8 review. [Decision layout](../app/src/main/java/com/sblashkov/yesnorandomizer/ui/DecisionLayout.kt)
- **Mixed-direction questions.** An English question in the Arabic UI placed
  the trailing question mark before the first word on both the main screen
  and the History card. The surrounding interface mirrors correctly. The
  question itself needs a reading direction based on its content.
- **Language picker discoverability.** Opening the picker from an explicit
  language starts the list at the selected language. **System default** is
  above it, so a user has to scroll up to discover how to return to the
  device setting. [Language picker](../app/src/main/java/com/sblashkov/yesnorandomizer/ui/LanguagePicker.kt)
- **Die editor wording.** On the compact German profile the Add title
  ellipsizes beside **Save**. The weight chips show multipliers with no
  visible label explaining what is weighted. The **Save** button stays in
  the toolbar when the keyboard opens.
- **Wide-screen toolbar alignment.** History and the editor place **Clear
  history** or **Save** at the edge of the window. Their list and form are
  centered in a narrower column, which makes the controls feel detached on
  a wide display. [Shared screen scaffold](../app/src/main/java/com/sblashkov/yesnorandomizer/ui/Subpage.kt)

#### Accessibility and palette follow-up

The tally can wrap and **Reset** has a 48 dp touch target. **Decide!** closes
the keyboard, and compact layouts allow a smaller die when Android reserves
more space for system bars. At larger text sizes, History, Float answer,
and Share stay visible below the scrollable result with the keyboard closed.
Main, History, floating, and exported questions use content-based text
direction. **System default** stays
at the top of the language picker even while the language list scrolls. The
shared toolbar is centered to the same maximum width as its content. The die
editor uses a shorter Add title and explains the weights. [Android Compose
touch targets](https://developer.android.com/develop/ui/compose/accessibility/api-defaults#minimum-touch-target-sizes)
· [Android text direction](https://developer.android.com/reference/kotlin/androidx/compose/ui/text/style/TextDirection)

The new palette pairs cobalt and terracotta with paper and ink neutrals.
Sanzo Wada's color-combination catalog informed the cool and warm pairing.
Current blue and blue-green forecasts informed the secondary teal. These are
design references, with contrast and label legibility verified for the app.
[Seigensha's catalog](https://en.seigensha.com/books/978-4-86152-247-5/)
· [Pantone Aqua Splash](https://www.pantone.com/articles/press-releases/pantone-announces-color-of-the-year-2027-aqua-splash)
· [WGSN and Coloro's 2027 forecast](https://www.wgsn.com/en/wgsn/press/press-releases/wgsn-and-coloro-reveal-colour-year-2027-luminous-blue-and-s/s-27-key)

| Role | Light | Dark |
| --- | --- | --- |
| Window and die surround | Paper `#FBF8F2` | Ink `#141C2D` |
| Yes and primary action | Cobalt `#234B9B` | Light cobalt `#AFC6FF` |
| No | Terracotta `#A6402B` | Light terracotta `#FFB49C` |
| Maybe and secondary accent | Teal `#0B6B72` | Light teal `#83DBD4` |

Oklch was used to compare the accents' perceived lightness and chroma.
The dark Yes and No colors have Oklch lightness of about 0.83, with different
hues. The app ships sRGB values and tests the actual text and face color pairs
against a 4.5:1 contrast floor. The light cobalt action label measures 8.23:1,
and the light History result has at least 6.17:1 against the card surface.
Material 3 assigns separate color roles for backgrounds, text, and controls.
[CSS Color 4](https://www.w3.org/TR/css-color-4/#specifying-oklab-oklch) ·
[Material tonal palettes](https://github.com/material-foundation/material-color-utilities/blob/main/concepts/dynamic_color_scheme.md)
· [WCAG minimum contrast](https://www.w3.org/WAI/WCAG21/Understanding/contrast-minimum.html)

The palette follows the device's light or dark mode and coordinates die
faces, the editor, picture-in-picture, widgets, and the share artwork. A
future curated preset could try deep teal `#0F6268` and ochre `#87510D`
on the same paper surface. These colors both exceed 6.5:1 with white text.

Emulator review covered a 360 × 640 dp phone at default and 150% text size
and a 960 × 600 dp landscape layout in Arabic. On Android 7, tapping
**Decide!** after typing dismissed the keyboard and showed the die and tally
in the compact viewport. The question shortcut still opened the keyboard.
Screenshots are in the ignored `build/ux-palette-review/` directory.

#### Decide button and widget themes

**Decide!** uses a separate berry accent, `#8A2C62` in light mode and
`#F89ECB` in dark mode. The rounded rectangle tightens on press and has a die
icon beside the 18 sp Nunito ExtraBold label. Nunito also appears in headings.
Body text keeps Android's system font, and Android supplies fallback glyphs
for scripts outside Nunito. The button keeps a 56 dp minimum and grows with
its label. Short landscape windows use less vertical spacing and a smaller
die to fit the controls. Contrast is 8.02:1 in light mode and 7.90:1 in dark mode.

Widget actions use the same color resources and a 48 dp button. The short row uses
the die icon with a localized accessibility label. Larger widgets use a bold
system label and the wide title can wrap to two lines. The launcher resolves
the widget's light and dark resources when applying cached `RemoteViews`.
Android 12 and higher also resolve accent-specific answer text this way, and
older versions use theme-aware neutral text on the same tinted answer cards.
[Material 3 buttons](https://developer.android.com/develop/ui/compose/components/button)
· [RemoteViews color resources](https://developer.android.com/reference/android/widget/RemoteViews#setColor(int,java.lang.String,int))

## Edge-to-edge

`MainActivity` calls `WindowCompat.setDecorFitsSystemWindows(window, false)`
before composing its UI, including before Android 15's edge-to-edge enforcement.
Versioned window themes supply transparent bars and cutout behavior; the insets
controller updates icon contrast at creation and on configuration changes.
The background fills the window. A shared `safeDrawingPadding()` boundary
protects the main toolbar, question, button and dice from system bars, display
cutouts and the keyboard. Settings and the die editor use scaffold insets and
scrollable content. The manifest uses `adjustResize` to support keyboard inset
delivery. [Android's edge-to-edge setup guide](https://developer.android.com/develop/ui/compose/system/setup-e2e)

`EdgeToEdgeTest` checks window coverage, safe content bounds, keyboard access,
system-bar icon appearance, modern cutout mode, and scrolling to the dice in
landscape. Before publishing, also check an older Android version and Android
15+, gesture and three-button navigation, light and
dark themes, and display cutouts. Verify that system bar icons remain readable,
the question and button are reachable with the keyboard open, and the editor's
focused field and Save action remain accessible.

### Play Console recommendations for version 3.0 (21)

Version 3.0 already called Activity's `enableEdgeToEdge()` and handled safe
drawing insets. The general recommendation did not identify a specific layout
failure, but the helper included the deprecated calls identified by Play.

The deprecated API call sites reported for this release were traced using its
exact `app/release/mapping.txt` and the DEX inside its AAB:

| Play call site | Original implementation |
| --- | --- |
| `zt.b` | `androidx.activity.EdgeToEdgeApi23.setUp` |
| `au.b` | `androidx.activity.EdgeToEdgeApi26.setUp` |
| `cu.b` | `androidx.activity.EdgeToEdgeApi29.setUp` |
| `eu.b` | `androidx.activity.EdgeToEdgeApi35.setUp` |
| `a1.l` | R8-generated helper that sets `layoutInDisplayCutoutMode` to `SHORT_EDGES` |

Inspection of the installed Activity 1.13.0 source confirms that these calls
belong to AndroidX's supported edge-to-edge implementation. The older paths set
system bar colors for compatibility; even the API 35 path explicitly sets both
bar colors to transparent. `SHORT_EDGES` is used on API 28-29; API 30+ uses
`ALWAYS` instead. The helper's generated class name is not evidence of an
accessibility bug. Obfuscated names can change with every build.

### Migration after the initial 3.1 bundle

The app now uses Android's documented
[manual edge-to-edge setup](https://developer.android.com/develop/ui/views/layout/edge-to-edge-manually)
to avoid retaining those runtime calls. Android generally recommends the Activity
helper; this app maintains the small amount of compatibility setup explicitly
because that helper still includes the deprecated APIs reported by Play.

- The theme makes the status bar transparent. Navigation is transparent on API
  26+, with the platform's button-navigation contrast protection on API 29+.
- API 24-25 retains a dark navigation scrim for its white-only navigation icons.
- `WindowInsetsControllerCompat` follows the app's light/dark configuration.
- API 30+ selects `always` cutout mode. `shortEdges` remains only in the API 28-29
  theme, where `always` is unavailable; the API 30 theme overrides it on newer OS
  versions. No runtime code writes `layoutInDisplayCutoutMode`.
- Existing safe drawing/IME insets, scrolling, and `adjustResize` remain active.

The optimized release AAB's DEX method and field tables were inspected: no
references to `Window.setStatusBarColor`, `Window.setNavigationBarColor`, or
`LayoutParams.layoutInDisplayCutoutMode` remain. R8 removed Activity's unused
edge-to-edge implementations. The unsigned verification artifact's SHA-256 is
`bfa1e1c1b742ac25c8655e44e1b40a531a52f579c1ac19953e16de9b9ea6f7b9`.
This does not certify Play Console's future analysis or alter recommendations
attached to release 21. Regenerate the signed AAB before uploading this fix.

Verification for this migration:

- `assembleDebug assembleDebugAndroidTest lintRelease bundleRelease` succeeded;
  release lint had no errors and the same 11 existing warnings.
- All four edge-to-edge tests passed on Android 14 (API 34), Android 15 (API 35),
  and Android 17 (API 37), each in light/gesture mode and dark/three-button mode
  with the tall cutout overlay enabled for the latter.
- The complete 20-test suite passed on API 37, including state restoration,
  rotation, language/theme changes, dice rendering, and picture-in-picture.
  The language test now scrolls to Spanish rather than assuming that it is
  initially visible in the picker.
- Android 15 light/dark screenshots were visually checked for system-bar
  contrast and control placement. API 24-29 compatibility resources were
  reviewed but were not exercised on an emulator in this run.
- Android Studio formatted all changed Kotlin/XML source with the saved user
  code style. The owner's previously signed AAB was preserved unchanged.

See [Android 15 window behavior changes](https://developer.android.com/about/versions/15/behavior-changes-15#edge-to-edge).

## Picture-in-picture

From startup and after each landing, **Float answer** pins the answer and optional
question in a compact, square window. Use the system PiP controls to return to
the app or close the window. Entry is explicit: pressing Home does not pin an
answer automatically. The button is hidden on devices without PiP support
(including Android 7.x), and unsuccessful entry shows a localized explanation.
The new strings cover all bundled languages.

Tap the PiP window to reveal Android's controls, then tap the circular-arrow
**New Answer** action to generate another answer without leaving PiP. Android
controls the action's position and visibility. New Answer updates the shared
answer and cube landing immediately, preserving the question and the result
when returning to the app. A new answer can randomly be the same as the previous
one. The
receiver is private to the app and is unregistered when the screen is disposed.
Its action icon comes from Google's Compose Material `Icons.Default.Refresh`,
rendered to the native bitmap required by Android's PiP API; there is no custom
SVG drawable to maintain.
See [Android's remote action guidance](https://developer.android.com/develop/ui/compose/system/pip-remote-actions).

On supported devices, Float answer stays in the layout and is disabled while the die is moving.
The cube is the only visible answer in the full app; the separate answer text
appears only in PiP, using the same primary (blue Yes) and tertiary (red No)
colors as the cube in both themes. The cube supplies the PiP transition bounds,
and the screen retains its scroll position when returning from PiP.

Landing rotations and texture labels share the `DiceFace` definitions. The
camera looks from negative Z, so the front lands at Y=180 degrees, the back at
Y=0, the left at Y=-90, and the right at Y=90. Top/bottom land at X=-90/+90.
This corrects the previous front/back and left/right answer reversals.

The activity declares PiP support and handles its size/configuration changes,
preserving the current question and dice state during entry and exit. Editing
controls and the GL dice are removed from composition in PiP; the compact view
shows a completed result and needs no background rendering. During entry, only
the theme background is composed; the answer appears centered after the system's
`onPictureInPictureModeChanged` callback signals that entry has finished. This
prevents the text from jumping between the full-screen crop and final PiP bounds.
Failed entry restores the normal screen. Android 12+ uses non-seamless resizing for
text. See [Android's PiP guidance](https://developer.android.com/develop/ui/views/picture-in-picture).

`PictureInPictureTest` checks that pinning is available at startup and disabled
during a roll, enters actual system PiP, verifies the compact content, and returns to the
same question and answer. Run it with `./gradlew connectedDebugAndroidTest` on a
PiP-capable device with PiP allowed for this app. Before publishing, also check
Android 8–11, Android 12+, and a device without PiP support; test empty and long
questions, resizing, closing/reopening, and denying PiP in system settings.

Regression coverage also checks stable control bounds over two rolls and no
duplicate result text, samples the actual GL surface at all six landing
rotations, and checks rendered PiP text colors for Yes/No in light/dark themes.

Verified on the Pixel 9 Pro XL Android 17 (API 37) emulator: all nine device tests
passed, including all six rendered landing faces, stable layout across rolls,
PiP colors in both themes, and PiP entry/content/return. Compact content is
checked through the system accessibility window because Compose's test API
excludes paused PiP windows. The return test waits for the system entry animation
to settle. Unit tests, debug APK compilation, and debug lint also passed (lint
retains the 10 existing resource/locale/icon warnings).

## Decision continuity

The question and selected Yes/No outcome now use saved instance state. Rotation,
theme changes, language changes and Activity recreation keep both values.
The saved outcome is a small stable value, not a resource ID or animation object;
on restoration the die lands on a matching face using the current language and
theme. If recreation interrupts a roll, it settles that roll's selected answer
and enables the controls. The current question, last recorded answer and per-mode
tally also survive ending the task. Widgets and the tile read the same preferences.
Reset clears the recorded result and tally. The main die still has a face available
to float. There is no browsable roll history.

`DecisionContinuityTest` exercises real Activity recreation, recreation during a
roll, rotation in both directions, and English/Spanish language changes.
`DiceStateRestorationTest` verifies saved Yes and No outcomes restore with matching
landing rotations. All 16 device tests passed on the API 37 emulator after this
change. See [Compose state saving](https://developer.android.com/develop/ui/compose/state-saving).

## Adaptive decision layout

The form is capped at 480 dp on large windows. Wide windows place the form and
die side by side; compact windows use a smaller title and scale the die to the
available height. Both arrangements retain scrolling for the keyboard and large
accessibility text. The question and selected outcome stay above the layout
branches, so changing arrangements preserves the decision.

`AdaptiveLayoutTest` checks that the form, die, and floating-answer control fit
inside the safe area and that wide layouts separate the form from the die.
`python scripts/verify-layouts.py` runs it on five emulator viewports and restores
the original display settings. All five passed on API 37: 360×640, 640×360,
432×768, 720×1280, and 1280×720 dp. Screenshots were also visually reviewed.

## Language and floating-answer controls

The language control has a standard button-sized touch target and opens a
bounded, scrollable dialog. Radio-button semantics identify the current choice;
the list opens at that choice, and Cancel/back dismiss it without changing the
language. The title and the clearer **Float answer** label are translated in all
18 bundled locales. This control still uses Android picture-in-picture.

The continuity tests now also switch the actual system light/dark setting and
restore it afterward. Language selection is exercised through the dialog,
including scrolling back to English while preserving the question and outcome.

Final UI verification: all 18 instrumentation tests passed on the API 37 emulator
through AndroidJUnitRunner, including actual PiP entry/action/return and rendered
die faces. Debug APKs, unit tests, and lint passed; lint has 0 errors and 12 existing
warnings. The Gradle connected-test runner stalled during device connection, so
the same installed instrumentation suite was run directly with `adb shell am
instrument -w com.sblashkov.yesnorandomizer.test/androidx.test.runner.AndroidJUnitRunner`.

## Dice perimeter during task resizing

The separate `GLSurfaceView` backing layer showed a faint rectangular edge while
Android shrank the app into the recent-apps overview. Matching its surface
format alone did not remove the edge. `DiceTextureView` now presents the existing
OpenGL renderer inside the app window so both scale together. Initial theme
colors and the saved rotation are supplied before the first GL frame, including
when returning from Float answer. The rendering still pauses while hidden.

[Before/after emulator captures](verification/dice-resize/README.md) show light
and dark mode during the actual overview animation. `DiceSurfaceRestoreTest`
also samples the composed display during stop/start, Home/restore, and PiP
return, then checks all four backing-region edges at three fractional scales.
The test waits for PiP entry to settle before restoring: Android can ignore a
restart while its entry animation is still running.

Verification on the API 37 emulator: all 19 instrumentation tests passed via
AndroidJUnitRunner, including rotation/language/theme continuity, the rendered
faces, and actual PiP entry/action/return. Debug APKs built successfully;
`lintDebug` reported 0 errors and 11 warnings. The deleted example tests account
for the lower baseline test count; the two surface regression tests are new.

## Cropped die after keyboard/window resizing

The [reported screenshot](../screenshots/cube_enlargement_example.png) is retained
as the visual reference for this regression.

The idle renderer could leave a permanently enlarged, off-center die after its
view grew. A deterministic emulator test reproduced the reported screenshot by
resizing the view from 160 to 300 dp, without typing, rolling, or changing language.
The colored die bounds in a normalized 256 px capture were `(101, 0)-(256, 129)`:
the die touched the top/right clipping edges instead of remaining centered.

TextureView updates its default buffer size during layout, but an existing EGL
window surface may still hold the old back buffer. Drawing the new viewport into
that old buffer produced a cropped frame. Since this renderer draws on demand,
there was no subsequent frame to correct it. Keyboard visibility/inset changes can
trigger the resize; no app keyboard shortcut or language-specific rendering is needed.

DiceTextureView now replaces only its EGL window surface before drawing after a
size change. It retains the EGL context, textures, theme colors, and rotation.
Paused views defer the work until resumed, and stale callbacks for a different
SurfaceTexture are ignored. This follows Android's
[buffer-resize guidance](https://developer.android.com/reference/android/graphics/SurfaceTexture#setDefaultBufferSize(int,%20int)).

`DiceResizeTest` exercises eleven idle sizes from 128 to 300 dp, including repeated
160-to-300 dp transitions, and checks actual rendered pixels for clipping and
centering. It deliberately avoids rolling or color updates that could mask the
stale frame by requesting another draw.

Verification: the resize regression failed before the fix on the first 160-to-300 dp
growth and passed afterward through all eleven sizes. All 17 selected emulator
tests passed, covering rendered faces/palettes, light/dark restore and perimeter
seams, actual PiP transitions, keyboard insets, and question/answer continuity through
rotation, language, and theme changes. Debug app/test APK builds and lint also passed.

## Decide button typography

The 56 dp primary button used a small-button `labelLarge` style (14 sp / 20 sp),
making its label look undersized. It now follows Material medium-button proportions:
`titleMedium` (16 sp / 24 sp), 24 dp horizontal padding, and 16 dp vertical padding.
The height is a minimum of 56 dp, rather than a fixed height, so accessibility text
can enlarge the control without clipping or shrinking the label. Wrapped labels
are centered. This follows the [Material button sizing guidance](https://developer.android.com/reference/kotlin/androidx/compose/material3/Button.composable).

The change is confined to the Decide button; shared typography is unchanged.
Version remains 3.4 (25).

Verified October 24, 2026: Android Studio formatting, debug app/test builds,
optimized diagnostic build, and lint passed (0 errors, 12 existing warnings).
All three existing phone layout checks passed, covering all 18 locales and
Arabic/German/Russian at 150% font scale. The optimized test app was visually
reviewed on the Pixel 9 Pro XL at normal and 200% text size. At 200%, the label
remained inside the enlarged button; the phone's original font setting was restored.
Emulator/tablet execution was unavailable because the emulator acceleration driver
was not installed. No test-specific source changes were needed.

After emulator acceleration was enabled, all nine existing layout checks passed
on the emulator at 448 x 997 dp, compact 360 x 640 dp, and landscape 1280 x 800 dp
viewports. Each viewport covered all 18 locales and Arabic/German/Russian at
150% text size. Actual app screenshots were also reviewed at normal size,
German at 200% on the compact phone, and Arabic in dark mode on the tablet.
The button label remained centered and unclipped, including the enlarged German
label. The 16 sp size was retained. Temporary display/font/theme settings were
restored. Review captures and runner output are in the ignored
`build/button-emulator-review/` folder.

## First-launch language selection

First launch now checks the full system language preference list in order, using
the first supported language. For example, Dutch followed by French and English
selects French. A supported language explicitly chosen in the app continues to
take priority; an empty or obsolete saved value uses the system preferences.
English is the fallback when no supported preference matches.

The resolver preserves exact variants such as `es-419`, then uses AndroidX's
language-and-script matching for regional preferences such as `fr-CA` to `fr` and
`zh-Hans-SG` to `zh-CN`. Unsupported scripts are skipped so a later supported
preference can match. Automatic selection does not create a saved picker choice.
The APK packages the app's supported resource locales. This lets Android skip
a language supplied only by a dependency and load the next supported language.

The picker is under **Settings → App language**. Selecting **System default**
clears the override. On Android 13 and later the picker and Android Settings
use the same per-app locale. An older explicit picker preference transfers once
if Android has no existing choice.
On upgrade, an Android override matching the current automatic language with
no saved picker choice is treated as the automatic selection written by older
versions. A different Android override is kept. On Android 12 and
earlier the app reads the saved picker choice and the device's ordered locales.

Verification on November 22, 2026: all eight language-resolution checks passed on
the API 37 emulator, covering preference order, regional matches for all 18
languages, exact variants, unsupported scripts, saved choices, and English
fallback. The existing real-picker regression also passed through all 18 entries,
retaining the die's pose and GPU resources. All 23 JVM tests passed; debug app and
test builds and lint passed with zero errors and ten existing warnings using the
updated build dependencies and compile SDK 37.1. Runner output is saved in the
ignored `build/language-selection-tests.txt` file.
