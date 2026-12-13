# Localized Play Store upload kit

Open [the upload workspace](index.html) directly in Chrome or Edge. No server is
needed. Select a language to see its app name, short description, full description,
feature graphic, eight phone images, and eight landscape tablet images on one page.
Every text field and image alt text has its own Copy button.

For release 3.8 (version code 29), copy the
[18-language release notes XML](release-notes-3.8.xml) into Play Console.
The workspace and freshly generated download bundles include this file.

Additional shared storefront assets:

- **English promo videos (22.4s, music + real dice SFX, no voiceover):**
  [video/promo-16x9-1920x1080.mp4](video/promo-16x9-1920x1080.mp4) (16:9 Play Store / YouTube) ·
  [video/promo-9x16-1080x1920.mp4](video/promo-9x16-1080x1920.mp4) (9:16 Shorts / social)
- **All 18 localized promo videos (`16:9` & `9:16`):** generated locally into
  `video/locales/<locale>/` via [video-tools/](video-tools/) (gitignored to keep repository size small;
  each language in [index.html](index.html) links straight to its local 16:9 and 9:16 cuts).
- **Editorial 3D app icon (`512 × 512` RGB PNG, matching the built app launcher icon):**
  [play-store-icon-editorial-512.png](../../2026-10/app-icon-options/play-store-icon-editorial-512.png)
- **Automated Play Console bulk uploader:** see [PLAY_CONSOLE_API_GUIDE.md](../../../tools/PLAY_CONSOLE_API_GUIDE.md) and [video-urls.json](video-urls.json).

Use **Copy folder path**, then paste the path into the Windows file picker's
address bar in Play Console. Select the eight numbered locale-specific files together. The **Open
folder** links show the folder in your browser; they do not launch Explorer.
Each image also has Open, Save and Copy file path actions.

Each language has a direct page at `locales/<locale>/index.html` and this layout:

```text
locales/en-US/
  index.html
  title.txt
  short-description.txt
  full-description.txt
  alt-text.json
  00-en-US-feature-1024x500.png                    1024 x 500
  phone/01-en-US-phone-1080x1920.png ... 08-...   1080 x 1920
  tablet-10-landscape/
    01-en-US-tablet-10in-landscape-1920x1080.png ... 08-...  1920 x 1080
```

Screenshot filenames follow `<order>-<locale>-<device>-<width>x<height>.png`.
The feature graphic uses `00-<locale>-feature-1024x500.png`. Each file is
therefore identifiable even when separated from its language folder.

[Download everything](all-locales.zip), or use the language ZIP links in the
workspace. **Extract the entire ZIP before opening its root `index.html`.** Both
the full ZIP and individual language ZIPs include a working offline page, text,
and images. Paths adapt to wherever you extract them. Individual ZIPs show only
their included language. Download and video links are hidden inside extracted packages.
ZIPs are reproducible local exports; the sources and PNGs are tracked in Git.

## Upload to each language listing

1. Copy App name, Short description and Full description into the matching fields.
2. Upload the `00-<locale>-feature-1024x500.png` file to the feature graphic field.
3. Select all eight images in `phone/` for the phone screenshot field.
4. Select all eight images in `tablet-10-landscape/` for the **10-inch tablet** field
   (and reuse the same 16:9 `1920 × 1080` set in the **7-inch tablet** slot).
5. Copy each image's alt text where Play offers that field.
6. Upload [promo-16x9-1920x1080.mp4](video/promo-16x9-1920x1080.mp4) to YouTube and paste its URL into Play Console's Promo Video field if desired.
7. Preview before publishing. These tools make no Play Console changes.

The eight-slide arc highlights:
1. Hero 3D Yes/No decision die
2. Custom weighted dice (`2–6` text/emoji choices, `1×–5×` weights) & Die Mode picker
3. Light & Dark home screen widgets (`1×2` compact + wide) & authentic Quick Settings tile
4. Dark mode, direct 3D swipe physics & Shake to roll settings
5. Roll History, Roll stats bars, Favorites & 3D Shareable Result Card
6. Floating answer (Picture-in-Picture) over other apps
7. Multi-preset `1–6` die & color-coded Roll tally sheet
8. 18 app languages & optional on-device question translation

The locale codes are en-US, es-ES, fr-FR, ar, es-419, de-DE, hi-IN, id, it-IT,
ja-JP, ko-KR, pl-PL, pt-BR, ru-RU, th, tr-TR, vi, and zh-CN. These match the
owner's stated 18 listings and the app's supported languages. Country-specific
custom store listings are a separate Play Console feature.

## Artwork and translations

The Tactile Editorial artwork matches the 3.8 palette (Deep Ink, Warm Paper,
Cobalt, Terracotta, Teal, and Berry) with bundled `Nunito ExtraBold` headings
and alternating Ink/Paper canvases. All headline, caption, and feature-graphic
translations are editable HTML text layers in
[templates/artwork.html](templates/artwork.html), driven by [i18n.json](i18n.json).
Arabic text uses RTL layout; its feature illustration is mirrored to place the
headline on the right. The templates choose fonts for the required scripts and
fit longer translations without clipping.

Screens inside the artwork are real emulator captures of the 3.8 app, with
localized questions (including dedicated `1–6` player-pick questions on number-die
rolls), controls, widgets, and Quick Settings tiles rendered directly through
`DecisionTileService`. Android system bars are cropped out; app controls and
answers are not painted over. The floating-answer panel comes from an actual
picture-in-picture window.

The 10-inch tablet set is captured at 2560 × 1600 with density 320 (1280 × 800 dp
before system insets), then composed into 1920 × 1080 landscape cards. System bars
are cropped while preserving app content. Portrait captures are rejected by both
the capture fixture and artwork exporter.

## Regenerate

From the repository root, with Node 22+, Python 3, Chrome and the Android SDK:

```powershell
node store-assets/2026-09/localized/prepare.mjs
.\gradlew.bat assembleDebug assembleDebugAndroidTest
$env:ANDROID_SERIAL = 'emulator-5554'
node store-assets/2026-09/localized/capture.mjs
node store-assets/2026-09/localized/capture.mjs --tablet
node store-assets/2026-09/localized/render.mjs
node store-assets/2026-09/localized/render.mjs --tablet
python store-assets/2026-09/localized/package.py
node store-assets/2026-09/localized/render.mjs --check
```

`capture.mjs` and `render.mjs` accept locale codes to process selected languages.
Use `ANDROID_SERIAL`, `ADB`, `STORE_APP_ID` and `CHROME` environment variables to override local
tool defaults. Capturing uses the opt-in `StoreListingCapture` instrumentation
utility, real taps and deterministic demo outcomes through the shared roll store.
Each locale has an isolated test run. Emulator
display, orientation, theme and language preferences are restored afterward.
The utility is skipped by normal test runs unless `storeLocales` is supplied.

Run the renderer without locale arguments for final packaging: this writes the
phone/feature report (162 images: 18 feature + 144 phone) and, with `--tablet`,
the tablet report (144 images) for **306 opaque RGB PNGs** total. Phone screenshots
are under 8 MB, and feature graphics and tablet screenshots are under 15 MB.
[copy-validation.json](copy-validation.json), [render-validation.json](render-validation.json),
[tablet-render-validation.json](tablet-render-validation.json), and
[validation.json](validation.json) record the text limits, browser layout checks,
and file integrity checks. [gallery-validation.json](gallery-validation.json) records
successful loading of all 17 graphics per language selection, direct language pages,
copy-button payloads, successful clipboard write requests, and narrow-screen layout.
`render.mjs --check` runs the workspace checks without rerendering images.

Repository-only review sheets: [phone 1](review/1.png), [2](review/2.png),
[3](review/3.png); [tablet 1](review/tablet-1.png), [2](review/tablet-2.png),
[3](review/tablet-3.png). Developer templates and validation reports are in the
repository; they are not required by the extracted upload workspace.

## References

- [Google Play localization and fallback graphics](https://support.google.com/googleplay/android-developer/answer/9844778?hl=en)
- [Preview assets, localization and alt text](https://support.google.com/googleplay/android-developer/answer/9866151?hl=en)
