"""Record 3 native-language live 3D clips per locale on emulator-5554.

Uses `cmd locale set-app-locales` + UTF-8 SharedPreferences injection via `run-as`
so every language (including Arabic RTL, Hindi, Thai, CJK, Korean, Cyrillic, Vietnamese)
gets native questions ("Pizza tonight?" / "Dinner tonight?"), zero blinking cursor,
and deterministic custom emoji preset (🍕 / 🍜 / 🌮).
"""
from __future__ import annotations

import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from xml.sax.saxutils import escape as xml_escape

TOOLS_DIR = Path(__file__).resolve().parent
LOCALIZED_DIR = TOOLS_DIR.parent
REPO_ROOT = LOCALIZED_DIR.parent.parent.parent
ADB = os.environ.get("ADB", "C:/Users/sblas/AppData/Local/Android/Sdk/platform-tools/adb.exe")
SERIAL = os.environ.get("ANDROID_SERIAL", "emulator-5554")
PKG = os.environ.get("STORE_APP_ID", "com.sblashkov.yesnorandomizer")
OUT_ROOT = REPO_ROOT / "build" / "video-clips"


def adb(*args: str, check: bool = True) -> subprocess.CompletedProcess:
    cmd = [ADB, "-s", SERIAL, *args]
    res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and res.returncode != 0:
        raise RuntimeError(f"adb failed: {' '.join(cmd)}\nstdout: {res.stdout}\nstderr: {res.stderr}")
    return res


def push_prefs(question: str, active_mode: str = "yes_no", rolls: int = 4, yes_c: int = 2, no_c: int = 2):
    q_esc = xml_escape(question)
    xml_body = f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="custom_die_presets_v1">custom_1|🍕 / 🍜 / 🌮;opt_1|🍕|3|0;opt_2|🍜|2|1;opt_3|🌮|1|2</string>
    <int name="custom_die_id_seq" value="1" />
    <string name="active_mode_pref">{active_mode}</string>
    <string name="shared_question_text">{q_esc}</string>
    <long name="shared_question_revision" value="500" />
    <string name="mode_yes_no_mode">yes_no</string>
    <string name="mode_yes_no_outcome">yes</string>
    <string name="mode_yes_no_prev_outcome">no</string>
    <string name="mode_yes_no_accent">primary</string>
    <string name="mode_yes_no_prev_accent">tertiary</string>
    <int name="mode_yes_no_rolls" value="{rolls}" />
    <int name="mode_yes_no_yes" value="{yes_c}" />
    <int name="mode_yes_no_no" value="{no_c}" />
    <string name="mode_yes_no_counts">yes|{yes_c};no|{no_c}</string>
    <int name="mode_yes_no_slot" value="0" />
    <long name="mode_yes_no_rev" value="500" />
    <string name="mode_custom_1_mode">custom_1</string>
    <string name="mode_custom_1_outcome">opt_1</string>
    <string name="mode_custom_1_label">🍕</string>
    <string name="mode_custom_1_accent">primary</string>
    <int name="mode_custom_1_rolls" value="0" />
    <int name="mode_custom_1_yes" value="0" />
    <int name="mode_custom_1_no" value="0" />
    <string name="mode_custom_1_counts"></string>
    <int name="mode_custom_1_slot" value="0" />
    <long name="mode_custom_1_rev" value="500" />
</map>
"""
    with tempfile.NamedTemporaryFile("w", encoding="utf-8", suffix=".xml", delete=False) as tf:
        tf.write(xml_body)
        tmp_path = tf.name
    try:
        adb("push", tmp_path, "/data/local/tmp/video_prefs.xml")
        adb("shell", "run-as", PKG, "cp", "/data/local/tmp/video_prefs.xml", "shared_prefs/decision_widget_prefs.xml")
        # Ensure shake is off and sound/classic speed are clean defaults
        with tempfile.NamedTemporaryFile("w", encoding="utf-8", suffix=".xml", delete=False) as tf2:
            tf2.write(
                "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
                "<map>\n"
                "    <boolean name=\"shake_enabled_pref\" value=\"false\" />\n"
                "    <boolean name=\"platform_language_migrated\" value=\"true\" />\n"
                "</map>\n"
            )
            tmp_path2 = tf2.name
        try:
            adb("push", tmp_path2, "/data/local/tmp/video_app_prefs.xml")
            adb("shell", "run-as", PKG, "cp", "/data/local/tmp/video_app_prefs.xml", "shared_prefs/yesnorandomizer_prefs.xml")
        finally:
            os.unlink(tmp_path2)
    finally:
        os.unlink(tmp_path)


def dump_ui() -> ET.Element:
    for _ in range(6):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        res = adb("shell", "cat", "/sdcard/ui.xml", check=False)
        if res.stdout and "<hierarchy" in res.stdout:
            return ET.fromstring(res.stdout[res.stdout.index("<hierarchy"):])
        time.sleep(0.35)
    raise RuntimeError("uiautomator dump failed")


def parse_bounds(bounds_str: str) -> tuple[int, int, int, int]:
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds_str)
    if not m:
        raise ValueError(f"Bad bounds: {bounds_str}")
    return int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4))


def find_bounds_by_text(root: ET.Element, needle: str) -> tuple[int, int] | None:
    for node in root.iter("node"):
        txt = (node.attrib.get("text", "") + " " + node.attrib.get("content-desc", "")).strip()
        if needle in txt and node.attrib.get("bounds"):
            x1, y1, x2, y2 = parse_bounds(node.attrib["bounds"])
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def find_mode_chip_and_decide(root: ET.Element, is_rtl: bool) -> tuple[tuple[int, int], tuple[int, int]]:
    """Find the top-row Die Mode chip and bottom full-width Decide button reliably in any language."""
    chip_candidates = []
    decide_candidates = []
    for node in root.iter("node"):
        if node.attrib.get("clickable") != "true" or not node.attrib.get("bounds"):
            continue
        x1, y1, x2, y2 = parse_bounds(node.attrib["bounds"])
        w, h = x2 - x1, y2 - y1
        cy = (y1 + y2) // 2
        cx = (x1 + x2) // 2
        # Top-bar mode chip sits around y=140..280, wider than icon buttons (w > 160)
        if 120 <= cy <= 290 and w >= 150:
            chip_candidates.append((cx, cy, w))
        # Primary full-width Decide button sits near bottom (y=1480..1730) and wide (w > 600)
        if 1450 <= cy <= 1760 and w >= 600:
            decide_candidates.append((cx, cy, w))

    if chip_candidates:
        # In RTL, mode chip is rightmost; in LTR, leftmost
        chip_candidates.sort(key=lambda c: c[0], reverse=is_rtl)
        chip = (chip_candidates[0][0], chip_candidates[0][1])
    else:
        chip = (868 if is_rtl else 212, 212)

    if decide_candidates:
        decide_candidates.sort(key=lambda c: c[2], reverse=True)
        decide = (decide_candidates[0][0], decide_candidates[0][1])
    else:
        decide = (540, 1620)
    return chip, decide


def launch_app(night: bool):
    adb("shell", "cmd", "uimode", "night", "yes" if night else "no")
    adb("shell", "am", "force-stop", PKG)
    time.sleep(0.25)
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(1.05)


def record_screen(remote_path: str, limit_sec: int) -> subprocess.Popen:
    adb("shell", "rm", "-f", remote_path, check=False)
    return subprocess.Popen(
        [ADB, "-s", SERIAL, "shell", "screenrecord", "--bit-rate", "12000000", "--time-limit", str(limit_sec), remote_path],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )


def record_locale(row: dict, dinner_question: str):
    locale = row["locale"]
    app_locale = row["appLocale"]
    question = row["question"]
    is_rtl = row.get("dir") == "rtl"
    out_dir = OUT_ROOT / locale
    out_dir.mkdir(parents=True, exist_ok=True)

    print(f"\n=== Recording live 3D clips for {locale} (appLocale={app_locale}) ===")
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", app_locale)

    # --- Clip 1: Light 3D Yes/No roll (5s) ---
    push_prefs(question, active_mode="yes_no", rolls=4, yes_c=2, no_c=2)
    launch_app(night=False)
    ui = dump_ui()
    chip_xy, decide_xy = find_mode_chip_and_decide(ui, is_rtl)
    print(f"  [{locale}] chip={chip_xy}, decide={decide_xy}")

    rec = record_screen("/sdcard/v_s1.mp4", 5)
    time.sleep(0.35)
    adb("shell", "input", "tap", str(decide_xy[0]), str(decide_xy[1]))
    rec.wait()
    time.sleep(0.35)
    adb("pull", "/sdcard/v_s1.mp4", str(out_dir / "clip_roll_light.mp4"))

    # --- Clip 2: Dark 3D double finger swipe (5s) ---
    push_prefs(question, active_mode="yes_no", rolls=3, yes_c=2, no_c=1)
    launch_app(night=True)
    rec = record_screen("/sdcard/v_s2.mp4", 5)
    time.sleep(0.30)
    adb("shell", "input", "swipe", "300", "980", "820", "820", "130")
    time.sleep(1.85)
    adb("shell", "input", "swipe", "790", "860", "280", "1050", "130")
    rec.wait()
    time.sleep(0.35)
    adb("pull", "/sdcard/v_s2.mp4", str(out_dir / "clip_swipe_dark.mp4"))

    # --- Clip 3: Custom Emoji Die ("Dinner tonight?", open mode sheet -> pick 🍕/🍜/🌮 -> Decide!) (6s) ---
    push_prefs(dinner_question, active_mode="yes_no", rolls=4, yes_c=2, no_c=2)
    launch_app(night=False)
    # Locate emoji row in sheet first
    adb("shell", "input", "tap", str(chip_xy[0]), str(chip_xy[1]))
    time.sleep(0.60)
    sheet_ui = dump_ui()
    emoji_xy = find_bounds_by_text(sheet_ui, "🍕") or (540, 1560)
    print(f"  [{locale}] emoji_row={emoji_xy}")
    adb("shell", "input", "keyevent", "4")
    time.sleep(0.55)

    rec = record_screen("/sdcard/v_s3.mp4", 6)
    time.sleep(0.35)
    adb("shell", "input", "tap", str(chip_xy[0]), str(chip_xy[1]))
    time.sleep(0.70)
    adb("shell", "input", "tap", str(emoji_xy[0]), str(emoji_xy[1]))
    time.sleep(0.65)
    adb("shell", "input", "tap", str(decide_xy[0]), str(decide_xy[1]))
    rec.wait()
    time.sleep(0.35)
    adb("pull", "/sdcard/v_s3.mp4", str(out_dir / "clip_custom_emoji.mp4"))

    adb("shell", "rm", "-f", "/sdcard/v_s1.mp4", "/sdcard/v_s2.mp4", "/sdcard/v_s3.mp4", check=False)
    print(f"  [{locale}] Saved 3 live clips cleanly.")


def main() -> int:
    selected = sys.argv[1:]
    i18n = json.loads((LOCALIZED_DIR / "i18n.json").read_text(encoding="utf-8"))
    vid_i18n = json.loads((TOOLS_DIR / "video-i18n.json").read_text(encoding="utf-8"))
    targets = [r for r in i18n if not selected or r["locale"] in selected]
    if not targets:
        raise SystemExit("No matching locales")

    try:
        adb("shell", "wm", "size", "1080x1920")
        adb("shell", "wm", "density", "420")
        adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
        adb("shell", "settings", "put", "system", "user_rotation", "0")
        adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "enter")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "clock", "-e", "hhmm", "1010")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "notifications", "-e", "visible", "false")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "battery", "-e", "level", "100", "-e", "plugged", "false")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "network", "-e", "wifi", "show", "-e", "level", "4", "-e", "mobile", "show", "-e", "datatype", "none")

        for row in targets:
            record_locale(row, vid_i18n[row["locale"]]["dinnerQuestion"])
    finally:
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "exit", check=False)
        adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "empty", check=False)
        adb("shell", "cmd", "uimode", "night", "no", check=False)
        adb("shell", "wm", "size", "reset", check=False)
        adb("shell", "wm", "density", "reset", check=False)
        adb("shell", "settings", "put", "system", "accelerometer_rotation", "1", check=False)
        adb("shell", "rm", "-f", "/data/local/tmp/video_prefs.xml", "/data/local/tmp/video_app_prefs.xml", check=False)

    print(f"\nRecorded {len(targets)} locales cleanly; emulator restored.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
