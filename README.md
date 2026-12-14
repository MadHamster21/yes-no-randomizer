# Random Decision Picker

An Android 3D decision die for an optional question (Play Store title:
**Random Decision Picker: Dice**, launcher label: **Random Picker**). Tap
**Decide!** for a weighted random roll, or swipe and release the die to choose a
face by momentum. On first launch the die already shows an answer. The tally
starts with the first roll.

- **Die modes** include **Yes / No**, **Yes / No / Maybe**, **Classic die**
  (dotted 1–6 pips), and up to 3 custom 2–6 option dice with per-option weights
  (`1×–5×`) that map evenly onto all 6 faces (`2`, `3`, or `6` total weight)
  with a live interactive 3D preview cube in the die editor. Built-in presets
  stay fair and read-only. Tap the preset name to switch dice or create/edit a
  custom die.
- **Float answer** shows the question and answer in picture-in-picture on supported
  devices. Its **New Answer** action rolls again. The share icon next to the
  result opens Android’s share sheet for a completed roll.
- The resizable home-screen widget and Quick Settings tile can roll without
  opening the app. The medium and wide widgets also let you edit the question.
  The short 1×2 widget rolls when you tap its full-width answer card.
  All surfaces share the current question, active die mode, last recorded answer
  and per-die roll counts. Tap the color-coded total in the app or long-press the
  Quick Settings tile to open **Roll tally**. Reset asks for confirmation and
  preserves the question and History.
- **History** opens a screen with the latest 20 completed rolls from all surfaces
  on this device. Tap the star to save a favorite. Each roll’s menu can roll the
  question again with its saved die or share a PNG result card. **Roll stats**
  shows recent counts and streaks.
- Settings include opt-in **Shake to roll** with three sensitivity levels,
  button roll speed, sound, haptics, question translation and a
  shortcut to pin a widget. Under **App language**, choose from 18 interface
  languages or follow the device with **System default**.
- Rolls work offline. Optional question translation uses on-device language
  detection and asks before downloading missing models over Wi-Fi.

See [dice gestures](docs/dice-gestures.md), [question translation](docs/question-translation.md)
and [app quality and verification](docs/app-quality.md). The privacy policy is
also accessible from Settings.
