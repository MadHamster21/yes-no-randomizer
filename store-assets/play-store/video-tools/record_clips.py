"""Record 4 native-language live v3.9 gameplay clips per locale on emulator-5554:
  1. clip_wheel_spin.mp4    — Light Mode Spin the Wheel (hand flick inertia + brass-peg clicks + spotlight)
  2. clip_dice_dark.mp4     — Dark Mode pull-down tool switch (Wheel -> 3D Die) + double 3D finger swipe
  3. clip_wheel_elim.mp4    — Light Mode Elimination Mode (2/6 left -> spin -> "The winner is…" -> Curtain Close Crowned Bloom -> Restore)
  4. clip_custom_weights.mp4 — Light Mode Custom Weighted Wheel Editor (live preview inertia spin + live weight & rim-notch boost)

Uses `cmd locale set-app-locales` + UTF-8 SharedPreferences injection via `run-as` so every
language renders authentic native labels, zero blinking cursors, and deterministic presets.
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
REPO_ROOT = LOCALIZED_DIR.parent.parent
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


def read_localized_food_strings(res_folder: str) -> tuple[str, list[str]]:
    """Read native app strings for built-in What to eat? wheel so custom weighted wheel is 100% localized."""
    base_xml = ET.parse(REPO_ROOT / "app/src/main/res/values/strings.xml").getroot()
    strings = {el.attrib["name"]: (el.text or "") for el in base_xml.findall("string")}
    loc_path = REPO_ROOT / "app/src/main/res" / res_folder / "strings.xml"
    if loc_path.is_file():
        loc_xml = ET.parse(loc_path).getroot()
        for el in loc_xml.findall("string"):
            strings[el.attrib["name"]] = el.text or ""
    title = strings.get("wheel_preset_food_title", "What to eat?")
    opts = [
        strings.get("wheel_food_pizza", "Pizza"),
        strings.get("wheel_food_ramen", "Ramen"),
        strings.get("wheel_food_tacos", "Tacos"),
        strings.get("wheel_food_sushi", "Sushi"),
        strings.get("wheel_food_burger", "Burger"),
    ]
    return title, opts


def escape_preset_field(s: str) -> str:
    return s.replace("\\", "\\\\").replace("|", "\\|").replace(";", "\\;").replace("\n", " ")


def push_prefs(
    question: str,
    active_mode: str = "wheel_food",
    roll_speed: str = "classic",
    custom_wheel_title: str = "What to eat?",
    custom_wheel_opts: list[str] | None = None,
    elim_enabled: bool = False,
    elim_keys: str = "",
    wheel_rolls: int = 2,
    previous_tool: str = "DICE",
):
    q_esc = xml_escape(question)
    opts = custom_wheel_opts or ["Pizza", "Ramen", "Tacos", "Sushi", "Burger"]
    weights = [3, 2, 2, 1, 1]
    encoded_opts = ";".join(
        f"opt_{i+1}|{escape_preset_field(lbl)}|{weights[i]}|{i}|1"
        for i, lbl in enumerate(opts[:5])
    )
    custom_wheel_str = xml_escape(f"wheel_custom_1|★ {escape_preset_field(custom_wheel_title)};{encoded_opts}")
    elim_xml = ""
    if elim_enabled:
        elim_xml = (
            f'    <boolean name="wheel_elim_enabled_wheel_food" value="true" />\n'
            f'    <string name="wheel_elim_keys_wheel_food">{xml_escape(elim_keys)}</string>\n'
        )
    xml_body = f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="seen_wheel_hint_v39" value="true" />
    <string name="previous_tool_pref">{xml_escape(previous_tool)}</string>
    <string name="last_dice_mode_pref">yes_no</string>
    <string name="last_wheel_mode_pref">wheel_food</string>
    <string name="custom_die_presets_v1">custom_1|🍕 / 🍜 / 🌮;opt_1|🍕|3|0;opt_2|🍜|2|1;opt_3|🌮|1|2</string>
    <int name="custom_die_id_seq" value="1" />
    <string name="custom_wheel_presets_v1">{custom_wheel_str}</string>
    <int name="custom_wheel_id_seq" value="1" />
    <string name="active_mode_pref">{xml_escape(active_mode)}</string>
    <string name="shared_question_text">{q_esc}</string>
    <long name="shared_question_revision" value="500" />
    <string name="wheel_question_text"></string>
    <long name="wheel_question_revision" value="500" />
    <string name="mode_yes_no_mode">yes_no</string>
    <string name="mode_yes_no_outcome">yes</string>
    <string name="mode_yes_no_prev_outcome">no</string>
    <string name="mode_yes_no_accent">primary</string>
    <string name="mode_yes_no_prev_accent">tertiary</string>
    <int name="mode_yes_no_rolls" value="3" />
    <int name="mode_yes_no_yes" value="2" />
    <int name="mode_yes_no_no" value="1" />
    <string name="mode_yes_no_counts">yes|2;no|1</string>
    <int name="mode_yes_no_slot" value="0" />
    <long name="mode_yes_no_rev" value="500" />
    <string name="mode_wheel_food_mode">wheel_food</string>
    <string name="mode_wheel_food_outcome">wheel_food_opt_1</string>
    <string name="mode_wheel_food_accent">primary</string>
    <int name="mode_wheel_food_rolls" value="{wheel_rolls}" />
    <string name="mode_wheel_food_counts">wheel_food_opt_1|1;wheel_food_opt_2|1</string>
    <int name="mode_wheel_food_slot" value="0" />
    <long name="mode_wheel_food_rev" value="500" />
{elim_xml}</map>
"""
    with tempfile.NamedTemporaryFile("w", encoding="utf-8", suffix=".xml", delete=False) as tf:
        tf.write(xml_body)
        tmp_path = tf.name
    try:
        adb("push", tmp_path, "/data/local/tmp/video_prefs.xml")
        adb("shell", "run-as", PKG, "cp", "/data/local/tmp/video_prefs.xml", "shared_prefs/decision_widget_prefs.xml")
        with tempfile.NamedTemporaryFile("w", encoding="utf-8", suffix=".xml", delete=False) as tf2:
            tf2.write(
                "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
                "<map>\n"
                f'    <string name="roll_speed_pref">{roll_speed}</string>\n'
                '    <boolean name="sound_enabled_pref" value="true" />\n'
                '    <boolean name="haptics_enabled_pref" value="true" />\n'
                '    <boolean name="shake_enabled_pref" value="false" />\n'
                '    <boolean name="platform_language_migrated" value="true" />\n'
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


def dump_ui() -> ET.Element | None:
    for attempt in range(8):
        adb("shell", "rm", "-f", "/sdcard/ui.xml", check=False)
        d = adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        res = adb("shell", "cat", "/sdcard/ui.xml", check=False)
        if res.stdout and "<hierarchy" in res.stdout:
            return ET.fromstring(res.stdout[res.stdout.index("<hierarchy"):])
        if attempt == 3:
            print(f"    [dump_ui retry {attempt+1}] {d.stdout.strip()} {d.stderr.strip()}")
        time.sleep(0.55)
    print("    [dump_ui] falling back to calibrated 1080x1920 coordinates")
    return None


def parse_bounds(bounds_str: str) -> tuple[int, int, int, int]:
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds_str)
    if not m:
        raise ValueError(f"Bad bounds: {bounds_str}")
    return int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4))


def find_bounds_by_text(root: ET.Element | None, needle: str) -> tuple[int, int, int, int] | None:
    if root is None:
        return None
    for node in root.iter("node"):
        txt = (node.attrib.get("text", "") + " " + node.attrib.get("content-desc", "")).strip()
        if needle in txt and node.attrib.get("bounds"):
            return parse_bounds(node.attrib["bounds"])
    return None


def find_all_text_centers(root: ET.Element | None, exact: str) -> list[tuple[int, int]]:
    if root is None:
        return []
    out = []
    for node in root.iter("node"):
        if node.attrib.get("text", "").strip() == exact and node.attrib.get("bounds"):
            x1, y1, x2, y2 = parse_bounds(node.attrib["bounds"])
            out.append(((x1 + x2) // 2, (y1 + y2) // 2))
    out.sort(key=lambda pt: pt[1])
    return out


def find_top_controls_and_decide(root: ET.Element | None, is_rtl: bool):
    """Find tool-mode-switcher, active preset pill, and primary Decide button reliably in any language."""
    top_clickables = []
    decide_candidates = []
    if root is not None:
        for node in root.iter("node"):
            if node.attrib.get("clickable") != "true" or not node.attrib.get("bounds"):
                continue
            x1, y1, x2, y2 = parse_bounds(node.attrib["bounds"])
            w, h = x2 - x1, y2 - y1
            cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
            if 110 <= cy <= 300:
                top_clickables.append((cx, cy, w, x1, x2))
            if 1420 <= cy <= 1780 and w >= 560:
                decide_candidates.append((cx, cy, w))

    # In LTR: tool-switcher is leftmost, active preset pill is right next to it (2nd from left).
    # In RTL: tool-switcher is rightmost, active preset pill is 2nd from right.
    top_clickables.sort(key=lambda c: c[0], reverse=is_rtl)
    switcher = (top_clickables[0][0], top_clickables[0][1]) if len(top_clickables) >= 1 else (972 if is_rtl else 108, 206)
    preset_pill = (top_clickables[1][0], top_clickables[1][1]) if len(top_clickables) >= 2 else (760 if is_rtl else 320, 206)

    if decide_candidates:
        decide_candidates.sort(key=lambda c: c[2], reverse=True)
        decide = (decide_candidates[0][0], decide_candidates[0][1])
    else:
        decide = (540, 1620)
    return switcher, preset_pill, decide


def launch_app(night: bool):
    adb("shell", "cmd", "statusbar", "collapse", check=False)
    adb("shell", "am", "force-stop", PKG)
    time.sleep(0.35)
    adb("shell", "cmd", "uimode", "night", "yes" if night else "no")
    time.sleep(0.55)
    adb("shell", "logcat", "-c", check=False)
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity")
    deadline = time.time() + 25.0
    while time.time() < deadline:
        res = adb("shell", "logcat", "-d", "-s", "ActivityTaskManager:I", check=False)
        if f"Displayed {PKG}/.MainActivity" in (res.stdout or ""):
            break
        time.sleep(0.40)
    time.sleep(1.80)


def run_gesture_script(script: str):
    """Run timed gestures directly inside one Android shell call (zero per-tap Windows adb overhead!)."""
    adb("shell", "sh", "-c", script)


def record_screen(remote_path: str, limit_sec: int) -> subprocess.Popen:
    adb("shell", "rm", "-f", remote_path, check=False)
    return subprocess.Popen(
        [ADB, "-s", SERIAL, "shell", "screenrecord", "--bit-rate", "12000000", "--time-limit", str(limit_sec), remote_path],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )


def record_locale(row: dict):
    locale = row["locale"]
    app_locale = row["appLocale"]
    res_folder = row["resource"]
    question = row["question"]
    is_rtl = row.get("dir") == "rtl"
    out_dir = OUT_ROOT / locale
    out_dir.mkdir(parents=True, exist_ok=True)
    food_title, food_opts = read_localized_food_strings(res_folder)

    print(f"\n=== Recording 4 v3.9 live clips for {locale} (appLocale={app_locale}) ===")
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", app_locale)

    # --- Clip 1: Light Mode Spin the Wheel (8s) — full Classic ceramic spin + spotlight + tally ---
    push_prefs(
        question, active_mode="wheel_food", roll_speed="classic",
        custom_wheel_title=food_title, custom_wheel_opts=food_opts, wheel_rolls=2
    )
    launch_app(night=False)
    ui = dump_ui()
    switcher_xy, preset_xy, decide_xy = find_top_controls_and_decide(ui, is_rtl)
    print(f"  [{locale}] switcher={switcher_xy}, preset={preset_xy}, decide={decide_xy}")

    rec = record_screen("/sdcard/v_s1.mp4", 8)
    run_gesture_script(
        f"sleep 0.55; input tap {decide_xy[0]} {decide_xy[1]}; sleep 5.5"
    )
    rec.wait()
    time.sleep(0.35)
    adb("pull", "/sdcard/v_s1.mp4", str(out_dir / "clip_wheel_spin.mp4"))

    # --- Clip 2: Dark Mode 3D Decision Die — two lively opposite-direction 3D finger swipes (8s) ---
    push_prefs(
        question, active_mode="yes_no", roll_speed="classic",
        custom_wheel_title=food_title, custom_wheel_opts=food_opts, previous_tool="WHEEL"
    )
    launch_app(night=True)
    rec = record_screen("/sdcard/v_s2.mp4", 8)
    run_gesture_script(
        "sleep 0.45; input swipe 290 990 820 810 120; "
        "sleep 2.55; input swipe 800 860 280 1050 120; sleep 2.8"
    )
    rec.wait()
    time.sleep(0.35)
    adb("pull", "/sdcard/v_s2.mp4", str(out_dir / "clip_dice_dark.mp4"))

    # --- Clip 3: Elimination Mode Finale (10s) — 2/6 left -> Quick spin -> "The winner is…" -> Curtain Close -> Restore ---
    push_prefs(
        question, active_mode="wheel_food", roll_speed="quick",
        custom_wheel_title=food_title, custom_wheel_opts=food_opts,
        elim_enabled=True,
        elim_keys="wheel_food_opt_3,wheel_food_opt_4,wheel_food_opt_5,wheel_food_opt_6",
        wheel_rolls=4,
    )
    launch_app(night=False)
    rec = record_screen("/sdcard/v_s3.mp4", 10)
    run_gesture_script(
        f"sleep 0.55; input tap {decide_xy[0]} {decide_xy[1]}; "
        f"sleep 3.25; input tap {decide_xy[0]} {decide_xy[1]}; sleep 3.5"
    )
    rec.wait()
    time.sleep(0.35)
    adb("pull", "/sdcard/v_s3.mp4", str(out_dir / "clip_wheel_elim.mp4"))

    # --- Clip 4: Custom Weighted Wheel Editor (9s) — live inertia preview flick + live weight & notch growth! ---
    push_prefs(
        question, active_mode="wheel_custom_1", roll_speed="classic",
        custom_wheel_title=food_title, custom_wheel_opts=food_opts, wheel_rolls=1
    )
    launch_app(night=False)
    # Open Wheel Mode sheet and enter the Custom Weighted Wheel Editor BEFORE recording!
    adb("shell", "input", "tap", str(preset_xy[0]), str(preset_xy[1]))
    time.sleep(0.75)
    sheet_ui = dump_ui()
    custom_row = find_bounds_by_text(sheet_ui, "★")
    if custom_row:
        rx1, ry1, rx2, ry2 = custom_row
        rcy = (ry1 + ry2) // 2
        row_buttons = []
        if sheet_ui is not None:
            for node in sheet_ui.iter("node"):
                if node.attrib.get("clickable") == "true" and node.attrib.get("bounds"):
                    bx1, by1, bx2, by2 = parse_bounds(node.attrib["bounds"])
                    bcy = (by1 + by2) // 2
                    bw = bx2 - bx1
                    if abs(bcy - rcy) <= 55 and 50 <= bw <= 165:
                        row_buttons.append(((bx1 + bx2) // 2, bcy))
        row_buttons.sort(key=lambda pt: pt[0], reverse=not is_rtl)
        edit_xy = row_buttons[1] if len(row_buttons) >= 2 else (860 if not is_rtl else 220, rcy)
    else:
        edit_xy = (860 if not is_rtl else 220, 1460)
    print(f"  [{locale}] custom_edit={edit_xy}")
    adb("shell", "input", "tap", str(edit_xy[0]), str(edit_xy[1]))
    time.sleep(1.10)

    editor_ui = dump_ui()
    plus_pts = find_all_text_centers(editor_ui, "+")
    if not plus_pts:
        adb("shell", "input", "swipe", "540", "1400", "540", "1120", "250")
        time.sleep(0.55)
        editor_ui = dump_ui()
        plus_pts = find_all_text_centers(editor_ui, "+")
    plus_xy = plus_pts[0] if plus_pts else (709 if not is_rtl else 370, 1672)
    prev_x = 845 if is_rtl else 235
    prev_y = 455
    print(f"  [{locale}] preview_center=({prev_x},{prev_y}), plus_weight={plus_xy}")

    rec = record_screen("/sdcard/v_s4.mp4", 9)
    run_gesture_script(
        f"sleep 0.55; input swipe {prev_x + 75} {prev_y - 75} {prev_x + 70} {prev_y + 95} 85; "
        f"sleep 2.05; input tap {plus_xy[0]} {plus_xy[1]}; "
        f"sleep 0.55; input tap {plus_xy[0]} {plus_xy[1]}; "
        f"sleep 0.55; input tap {plus_xy[0]} {plus_xy[1]}; "
        f"sleep 0.65; input swipe {prev_x + 75} {prev_y - 75} {prev_x + 70} {prev_y + 95} 85; sleep 2.2"
    )
    rec.wait()
    time.sleep(0.35)
    adb("pull", "/sdcard/v_s4.mp4", str(out_dir / "clip_custom_weights.mp4"))

    adb("shell", "rm", "-f", "/sdcard/v_s1.mp4", "/sdcard/v_s2.mp4", "/sdcard/v_s3.mp4", "/sdcard/v_s4.mp4", check=False)
    print(f"  [{locale}] Saved 4 live v3.9 clips cleanly.")


def main() -> int:
    selected = sys.argv[1:]
    i18n = json.loads((LOCALIZED_DIR / "i18n.json").read_text(encoding="utf-8"))
    targets = [r for r in i18n if not selected or r["locale"] in selected]
    if not targets:
        raise SystemExit("No matching locales")

    try:
        adb("shell", "am", "force-stop", PKG)
        time.sleep(0.35)
        adb("shell", "wm", "size", "1080x1920")
        adb("shell", "wm", "density", "420")
        time.sleep(0.55)
        adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
        adb("shell", "settings", "put", "system", "user_rotation", "0")
        adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "enter")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "clock", "-e", "hhmm", "1010")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "notifications", "-e", "visible", "false")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "battery", "-e", "level", "100", "-e", "plugged", "false")
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "network", "-e", "wifi", "show", "-e", "level", "4", "-e", "mobile", "show", "-e", "datatype", "none")

        for row in targets:
            record_locale(row)
    finally:
        adb("shell", "am", "force-stop", PKG, check=False)
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "exit", check=False)
        adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "empty", check=False)
        adb("shell", "cmd", "uimode", "night", "no", check=False)
        adb("shell", "wm", "size", "reset", check=False)
        adb("shell", "wm", "density", "reset", check=False)
        adb("shell", "settings", "put", "system", "accelerometer_rotation", "1", check=False)
        adb("shell", "rm", "-f", "/data/local/tmp/video_prefs.xml", "/data/local/tmp/video_app_prefs.xml", check=False)

    print(f"\nRecorded {len(targets)} locale(s) cleanly; emulator restored.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
