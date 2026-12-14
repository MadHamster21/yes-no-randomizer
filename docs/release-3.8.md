# Release 3.8 (29)

Version 3.8 (29) on `main` includes all four Phase 2 milestones.

- Roll from the resizable home screen widget, Quick Settings tile, or floating
  answer. The current question, die, answer, and tally stay in sync. The short
  1×2 widget uses the whole card for the answer and rolls when tapped. The
  widget palette follows the system theme.
- Pick Yes/No, Yes/No/Maybe, or a dotted **Classic die** (1–6 pips). Create up
  to 3 custom dice with two to six weighted text or emoji choices (`1×–5×`
  totaling 2, 3, or 6 faces) and inspect all six faces live on a draggable 3D
  preview cube inside the die editor. Built-in presets are read-only so standard
  odds stay fair.
- Branded as **Random Decision Picker: Dice** on Google Play, with split
  on-device naming (**Random Picker** on the launcher icon, widgets, and Quick
  Settings tile; **Random Decision Picker** on 3D share cards and Settings).
- Tap the color-coded tally to see every option and its count. Reset requires
  confirmation and preserves History. Tap the total on medium and wide widgets
  or long-press the Quick Settings tile to open the same tally. The tile’s tally
  includes an **Open app** shortcut.
- Review the last 20 rolls, pin favorites, see recent random-roll stats, and
  share a 3D result card from History or the latest completed result. History
  stays on the device.
- Enable Shake to roll in Settings and choose Low, Medium, or High sensitivity.
- Settings, the die editor, and History have their own screens. The refreshed
  die-first interface puts a rounded question input with quick clear at the top,
  centers the 3D die and compact tally, docks the berry Decide button with
  Float answer and Share in the thumb zone, moves History into the top bar next
  to Settings, presents Die mode as a bottom sheet with delete confirmation,
  color-codes History badges and Roll Stats bars, groups Settings into Material
  3 cards, and adapts cleanly to large text and compact landscape windows.
- **App language** is under Settings. The picker and Android app language
  settings use the same selection on Android 13 and later. The app honors the
  ordered system language preferences
  when using System default.

## Play Console handoff

1. Build and sign **3.8 (29)** in Android Studio with the existing upload key.
2. Publish the revised [privacy policy](../app/privacy_policy.txt) to the app’s
   existing hosted privacy page before releasing the update.
3. Refresh the phone and 10-inch landscape tablet screenshots in the
   [upload workspace](../store-assets/2026-09/localized/index.html) before uploading
   the 18 listings. The current captures predate the new navigation, tally, Decide
   styling, and full-width 1×2 widget. The Portuguese listing is **pt-BR**.
4. Paste the entire [Play Console release notes](../store-assets/2026-09/localized/release-notes-3.8.xml)
   file into the release notes field. The 18 language blocks use Play Console’s
   locale tags in the supplied order.
