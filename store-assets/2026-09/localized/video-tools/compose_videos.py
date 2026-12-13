"""Compose localized 16:9 (1920x1080) and 9:16 (1080x1920) promo videos for all 18 locales.

Features:
- Language-neutral stereo soundtrack: 112 BPM warm Rhodes/bass/percussion groove resolving right
  on the End Card + real app dice_land.wav SFX auto-synced to each clip's exact 3D landing frames!
- Zero zoompan jitter (rock-solid steady localized Slide 3 Widgets/QS & Slide 5 History/Share Card).
- Native RTL phone-cradle placement on Arabic 16:9 videos.
"""
from __future__ import annotations

import json
import math
import os
from pathlib import Path
import shutil
import subprocess
import sys
import wave
import numpy as np
from PIL import Image, ImageDraw
import imageio_ffmpeg

TOOLS_DIR = Path(__file__).resolve().parent
LOCALIZED_DIR = TOOLS_DIR.parent
REPO_ROOT = LOCALIZED_DIR.parent.parent.parent
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()
BACKDROPS_ROOT = REPO_ROOT / "build" / "video-backdrops"
CLIPS_ROOT = REPO_ROOT / "build" / "video-clips"
WORK_ROOT = REPO_ROOT / "build" / "video-work"
VIDEO_OUT_ROOT = LOCALIZED_DIR / "video"
DICE_LAND_WAV = REPO_ROOT / "app" / "src" / "main" / "res" / "raw" / "dice_land.wav"

SR = 44100


def run(cmd: list[str]) -> subprocess.CompletedProcess:
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"FFmpeg failed:\n{' '.join(cmd)}\n{res.stderr}")
    return res


def load_wav_mono(path: Path) -> np.ndarray:
    with wave.open(str(path), "rb") as wf:
        ch, sr, sw = wf.getnchannels(), wf.getframerate(), wf.getsampwidth()
        assert sr == SR and sw == 2
        data = np.frombuffer(wf.readframes(wf.getnframes()), dtype=np.int16).astype(np.float64) / 32768.0
        if ch > 1:
            data = data.reshape(-1, ch).mean(axis=1)
        return data


def fft_bandpass(x: np.ndarray, low_hz: float, high_hz: float) -> np.ndarray:
    n = len(x)
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    mask = np.ones_like(freqs)
    if low_hz > 0:
        mask *= 1.0 / (1.0 + (low_hz / np.maximum(freqs, 1e-6)) ** 4)
    if high_hz < SR / 2:
        mask *= 1.0 / (1.0 + (freqs / high_hz) ** 4)
    return np.fft.irfft(spec * mask, n=n)


def synthesize_rhodes_chord(freqs, dur_sec, amp=0.14):
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    left = np.zeros(n, dtype=np.float64)
    right = np.zeros(n, dtype=np.float64)
    body_env = (1.0 - np.exp(-t * 95.0)) * np.exp(-t * 1.40)
    tine_env = (1.0 - np.exp(-t * 280.0)) * np.exp(-t * 11.0)
    trem_l = 1.0 + 0.06 * np.sin(2 * math.pi * 3.8 * t)
    trem_r = 1.0 + 0.06 * np.sin(2 * math.pi * 3.8 * t + math.pi * 0.65)
    for idx, f in enumerate(freqs):
        strum = int(idx * 0.0045 * SR)
        if strum >= n:
            continue
        m = n - strum
        ts = t[:m]
        sig = (
            1.00 * np.sin(2 * math.pi * f * ts)
            + 0.24 * np.sin(2 * math.pi * (2.0 * f) * ts) * np.exp(-ts * 2.4)
            + 0.08 * np.sin(2 * math.pi * (3.0 * f) * ts) * np.exp(-ts * 4.5)
            + 0.14 * np.sin(2 * math.pi * (4.0 * f) * ts) * tine_env[:m]
        ) * body_env[:m]
        pan = 0.35 + 0.30 * (idx / max(1, len(freqs) - 1))
        left[strum:] += sig * (1.0 - pan) * amp
        right[strum:] += sig * pan * amp
    left = fft_bandpass(left * trem_l, 70, 3200)
    right = fft_bandpass(right * trem_r, 70, 3200)
    return np.column_stack([left, right])


def synthesize_bell_pluck(freq, dur_sec, amp=0.065, pan=0.5):
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    env = (1.0 - np.exp(-t * 240.0)) * np.exp(-t * 4.2)
    sig = (
        1.00 * np.sin(2 * math.pi * freq * t)
        + 0.22 * np.sin(2 * math.pi * 2.0 * freq * t) * np.exp(-t * 6.0)
        + 0.10 * np.sin(2 * math.pi * 3.0 * freq * t) * np.exp(-t * 9.0)
    ) * env * amp
    sig = fft_bandpass(sig, 200, 4800)
    return np.column_stack([sig * (1.0 - pan), sig * pan])


def synthesize_bass_note(freq, dur_sec, amp=0.20):
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    env = (1.0 - np.exp(-t * 70.0)) * np.exp(-t * 2.2)
    sig = (
        0.78 * np.sin(2 * math.pi * freq * t)
        + 0.32 * np.sin(2 * math.pi * 2.0 * freq * t) * np.exp(-t * 3.5)
        + 0.10 * np.sin(2 * math.pi * 3.0 * freq * t) * np.exp(-t * 7.0)
    ) * env * amp
    sig = fft_bandpass(sig, 38, 420)
    return np.column_stack([sig, sig])


def synthesize_kick(amp=0.23):
    n = int(SR * 0.14)
    t = np.arange(n, dtype=np.float64) / SR
    freq_t = 48.0 + 75.0 * np.exp(-t * 38.0)
    phase = 2.0 * math.pi * np.cumsum(freq_t) / SR
    env = (1.0 - np.exp(-t * 400.0)) * np.exp(-t * 24.0)
    click = np.exp(-t * 220.0) * 0.15 * np.sin(2 * math.pi * 850.0 * t)
    sig = (np.sin(phase) * env + click) * amp
    return np.column_stack([sig, sig])


def synthesize_rim_snap(rng, amp=0.11):
    n = int(SR * 0.065)
    t = np.arange(n, dtype=np.float64) / SR
    noise = rng.standard_normal(n)
    snap = fft_bandpass(noise, 1100, 4600) * np.exp(-t * 75.0)
    wood = np.sin(2 * math.pi * 920.0 * t) * np.exp(-t * 95.0) * 0.55
    sig = (snap * 0.8 + wood) * (1.0 - np.exp(-t * 900.0)) * amp
    return np.column_stack([sig * 0.96, sig * 1.04])


def synthesize_shaker(rng, amp=0.034):
    n = int(SR * 0.055)
    t = np.arange(n, dtype=np.float64) / SR
    noise = rng.standard_normal(n)
    sh = fft_bandpass(noise, 5200, 11500) * (1.0 - np.exp(-t * 180.0)) * np.exp(-t * 68.0) * amp
    return np.column_stack([sh * 1.06, sh * 0.94])


def synthesize_ui_tap(amp=0.42):
    n = int(SR * 0.025)
    t = np.arange(n, dtype=np.float64) / SR
    sig = (
        0.7 * np.sin(2 * math.pi * 1650.0 * t) * np.exp(-t * 190.0)
        + 0.4 * np.sin(2 * math.pi * 680.0 * t) * np.exp(-t * 140.0)
    ) * (1.0 - np.exp(-t * 1200.0)) * amp
    return np.column_stack([sig, sig])


def synthesize_swipe_whoosh(rng, dur_sec=0.18, amp=0.34):
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    noise = rng.standard_normal(n)
    env = np.sin(math.pi * t / dur_sec) ** 1.6
    low_air = fft_bandpass(noise, 260, 1150) * env * 0.85
    high_air = fft_bandpass(noise, 1400, 3200) * (env ** 2.2) * 0.35
    sig = (low_air + high_air) * amp
    return np.column_stack([sig * 0.95, sig * 1.05])


def mix_in(buf, sample, start_sec, gain=1.0):
    i0 = int(round(start_sec * SR))
    if i0 < 0 or i0 >= len(buf):
        return
    m = min(len(sample), len(buf) - i0)
    if sample.ndim == 1:
        buf[i0:i0 + m, 0] += sample[:m] * gain
        buf[i0:i0 + m, 1] += sample[:m] * gain
    else:
        buf[i0:i0 + m] += sample[:m] * gain


_MUSIC_CACHE: dict[tuple[float, float], np.ndarray] = {}


def build_music_groove(total_sec: float, end_card_sec: float) -> np.ndarray:
    key = (round(total_sec, 3), round(end_card_sec, 3))
    if key in _MUSIC_CACHE:
        return _MUSIC_CACHE[key].copy()
    rng = np.random.default_rng(2026)
    n = int(math.ceil(total_sec * SR))
    music = np.zeros((n, 2), dtype=np.float64)
    bpm = 112.0
    beat = 60.0 / bpm
    bar = 4.0 * beat
    progression = [
        ([174.61, 220.00, 261.63, 329.63, 440.00], 87.31,  [(1.5, 659.25), (3.0, 587.33)]),
        ([196.00, 246.94, 293.66, 329.63, 493.88], 98.00,  [(1.5, 587.33), (3.0, 659.25)]),
        ([164.81, 196.00, 246.94, 293.66, 392.00], 82.41,  [(1.5, 783.99), (3.0, 659.25)]),
        ([220.00, 261.63, 329.63, 392.00, 493.88], 110.00, [(1.5, 523.25), (3.0, 587.33)]),
    ]
    resolve_chord = ([130.81, 196.00, 246.94, 293.66, 329.63, 523.25], 65.41)
    kick_hit = synthesize_kick(amp=0.23)
    rim_hit = synthesize_rim_snap(rng, amp=0.11)
    shaker_strong = synthesize_shaker(rng, amp=0.034)
    shaker_soft = synthesize_shaker(rng, amp=0.019)
    resolve_bar = int(round(end_card_sec / bar))
    perc_stop_sec = resolve_bar * bar - 0.05

    for b in range(resolve_bar + 1):
        bar_t = b * bar
        if bar_t >= total_sec:
            break
        if b == resolve_bar:
            rem = max(0.5, total_sec - bar_t + 0.3)
            mix_in(music, synthesize_rhodes_chord(resolve_chord[0], rem, amp=0.18), bar_t)
            mix_in(music, synthesize_bass_note(resolve_chord[1], min(2.8, rem), amp=0.20), bar_t)
            mix_in(music, synthesize_bell_pluck(783.99, 1.4, amp=0.055, pan=0.42), bar_t + 0.02)
            mix_in(music, synthesize_bell_pluck(1046.50, 1.8, amp=0.048, pan=0.58), bar_t + 0.28)
            continue
        freqs, bass_f, motifs = progression[b % 4]
        mix_in(music, synthesize_rhodes_chord(freqs, 1.40 * beat, amp=0.15), bar_t)
        mix_in(music, synthesize_rhodes_chord(freqs[1:], 1.20 * beat, amp=0.11), bar_t + 2.5 * beat)
        if b >= 1:
            for idx_m, (m_beat, m_freq) in enumerate(motifs):
                mix_in(music, synthesize_bell_pluck(m_freq, 0.75 * beat, amp=0.048, pan=0.38 if idx_m == 0 else 0.62), bar_t + m_beat * beat)
        mix_in(music, synthesize_bass_note(bass_f, 1.3 * beat, amp=0.21), bar_t)
        mix_in(music, synthesize_bass_note(bass_f, 1.1 * beat, amp=0.155), bar_t + 2.5 * beat)
        if b % 2 == 1:
            mix_in(music, synthesize_bass_note(bass_f * 1.1225, 0.55 * beat, amp=0.115), bar_t + 3.5 * beat)
        for k_beat, k_gain in [(0.0, 1.0), (2.0, 0.85), (3.5, 0.55)]:
            if bar_t + k_beat * beat < perc_stop_sec:
                mix_in(music, kick_hit, bar_t + k_beat * beat, gain=k_gain)
        for r_beat, r_gain in [(1.0, 0.95), (3.0, 1.0)]:
            if bar_t + r_beat * beat < perc_stop_sec:
                mix_in(music, rim_hit, bar_t + r_beat * beat, gain=r_gain)
        for eighth in range(8):
            offset = (eighth * 0.5 + (0.04 if eighth % 2 == 1 else 0.0)) * beat
            if bar_t + offset < perc_stop_sec:
                mix_in(music, shaker_strong if eighth % 2 == 0 else shaker_soft, bar_t + offset)

    fi, fo = int(0.18 * SR), int(1.15 * SR)
    music[:fi] *= np.linspace(0.0, 1.0, fi)[:, None]
    music[-fo:] *= np.linspace(1.0, 0.0, fo)[:, None]
    _MUSIC_CACHE[key] = music
    return music.copy()


def measure_clip_diffs(clip_path: Path) -> np.ndarray:
    """Measure 10fps mean frame-to-frame motion to auto-sync SFX with ±50ms accuracy."""
    cmd = [FFMPEG, "-i", str(clip_path), "-vf", "fps=10,crop=1080:1732:0:128,scale=120:192",
           "-f", "rawvideo", "-pix_fmt", "rgb24", "-"]
    res = subprocess.run(cmd, capture_output=True)
    buf = np.frombuffer(res.stdout, dtype=np.uint8)
    fsize = 120 * 192 * 3
    nframes = len(buf) // fsize
    if nframes < 3:
        return np.zeros(1)
    frames = buf[:nframes * fsize].reshape((nframes, 192, 120, 3)).astype(np.float32)
    return np.mean(np.abs(frames[1:] - frames[:-1]), axis=(1, 2, 3))


def detect_sfx_for_clips(clip_dir: Path, trims: dict[str, float]) -> dict[str, list[tuple[str, float, float]]]:
    """Auto-detect exact 3D die landing and tap/swipe timestamps for any locale's live clips."""
    # S1: tap near start (first diff > 4), land = last spike > 4 followed by calm (< 0.5)
    d1 = measure_clip_diffs(clip_dir / "clip_roll_light.mp4")
    s1_spikes = [i for i, v in enumerate(d1) if v > 4.0]
    t1_tap = max(0.05, ((s1_spikes[0] + 1) / 10.0) - trims["s1"]) if s1_spikes else 0.25
    # Last active frame before sustained rest
    active1 = [i for i, v in enumerate(d1) if v > 3.0]
    t1_land = max(1.5, ((active1[-1] + 1) / 10.0) - trims["s1"]) if active1 else 2.75

    # S2: two swipes separated by a calm gap around 1.4..2.3s
    d2 = measure_clip_diffs(clip_dir / "clip_swipe_dark.mp4")
    s2_first = [i for i, v in enumerate(d2[:22]) if v > 3.5]
    s2_second = [i for i, v in enumerate(d2[20:], start=20) if v > 3.5]
    t2_sw1 = max(0.05, ((s2_first[0] + 1) / 10.0) - trims["s2"]) if s2_first else 0.25
    t2_ld1 = max(0.9, ((s2_first[-1] + 1) / 10.0) - trims["s2"]) if s2_first else 1.75
    t2_sw2 = max(1.8, ((s2_second[0] + 1) / 10.0) - trims["s2"]) if s2_second else 2.25
    t2_ld2 = min(4.35, max(3.2, ((s2_second[-1] + 1) / 10.0) - trims["s2"])) if s2_second else 4.15

    # S3: sheet open (>20), sheet pick (>20 after open), Decide tap (~1.6..2.2s), land (last active > 3.0)
    d3 = measure_clip_diffs(clip_dir / "clip_custom_emoji.mp4")
    big3 = [i for i, v in enumerate(d3[:20]) if v > 18.0]
    t3_open = ((big3[0] + 1) / 10.0) - trims["s3"] if big3 else 0.65
    pick_cand = [i for i in big3 if i >= (big3[0] + 4)] if big3 else []
    t3_pick = ((pick_cand[0] + 1) / 10.0) - trims["s3"] if pick_cand else t3_open + 0.60
    roll3 = [i for i, v in enumerate(d3) if i >= int((t3_pick + 0.35) * 10) and v > 4.0]
    t3_dec = ((roll3[0] + 1) / 10.0) - trims["s3"] if roll3 else 1.85
    t3_land = min(4.8, ((roll3[-1] + 1) / 10.0) - trims["s3"]) if roll3 else 4.40

    return {
        "s1": [("tap", t1_tap, 0.95), ("land", t1_land, 1.05)],
        "s2": [("swipe", t2_sw1, 1.00), ("land", t2_ld1, 1.00), ("swipe", t2_sw2, 1.00), ("land", t2_ld2, 1.05)],
        "s3": [("tap", max(0.2, t3_open), 0.90), ("tap", max(0.6, t3_pick), 0.90), ("tap", max(1.2, t3_dec), 0.95), ("land", t3_land, 1.10)],
    }


def compose_audio_mix(total_sec: float, end_card_sec: float, sfx_events, out_wav: Path):
    rng = np.random.default_rng(777)
    n = int(math.ceil(total_sec * SR))
    music = build_music_groove(total_sec, end_card_sec) * 1.45

    sfx = np.zeros((n, 2), dtype=np.float64)
    dice_land = load_wav_mono(DICE_LAND_WAV)
    dice_land = dice_land / (np.max(np.abs(dice_land)) + 1e-9) * 0.92
    ui_tap = synthesize_ui_tap(amp=0.42)
    whoosh_swipe = synthesize_swipe_whoosh(rng, dur_sec=0.18, amp=0.34)
    whoosh_trans = synthesize_swipe_whoosh(rng, dur_sec=0.24, amp=0.22)

    duck = np.ones(n, dtype=np.float64)
    for kind, t_sec, gain in sfx_events:
        if kind == "land":
            mix_in(sfx, dice_land, t_sec, gain=gain)
            i0 = max(0, int((t_sec - 0.015) * SR))
            i1 = min(n, int((t_sec + 0.14) * SR))
            if i1 > i0:
                duck[i0:i1] = np.minimum(duck[i0:i1], 1.0 - 0.28 * np.sin(np.linspace(0.0, math.pi, i1 - i0)))
        elif kind == "tap":
            mix_in(sfx, ui_tap, t_sec, gain=gain)
        elif kind == "swipe":
            mix_in(sfx, whoosh_swipe, t_sec, gain=gain)
        elif kind == "trans":
            mix_in(sfx, whoosh_trans, t_sec, gain=gain)

    mix = np.tanh((music * duck[:, None] + sfx) * 1.15) * 0.90
    pcm = np.clip(mix * 32767.0, -32767, 32767).astype(np.int16)
    with wave.open(str(out_wav), "wb") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.ravel().tobytes())


def ensure_rounded_mask(w: int, h: int, r: int) -> Path:
    WORK_ROOT.mkdir(parents=True, exist_ok=True)
    p = WORK_ROOT / f"mask_{w}x{h}_r{r}.png"
    if not p.is_file():
        scale = 4
        img = Image.new("L", (w * scale, h * scale), 0)
        ImageDraw.Draw(img).rounded_rectangle([0, 0, w * scale - 1, h * scale - 1], radius=r * scale, fill=255)
        img.resize((w, h), Image.Resampling.LANCZOS).save(p)
    return p


def build_live_scene(bg_path: Path, clip_path: Path, is_rtl: bool, mode: str, trim_start: float, duration: float, out_mp4: Path):
    if mode == "land":
        sx, sy, sw, sh, radius = (152 if is_rtl else 1188), 74, 580, 932, 36
    else:
        sx, sy, sw, sh, radius = 150, 492, 780, 1252, 36
    mask_path = ensure_rounded_mask(sw, sh, radius)
    fc = (
        f"[1:v]trim=start={trim_start},setpts=PTS-STARTPTS,"
        f"tpad=stop_mode=clone:stop_duration=2.5,"
        f"trim=duration={duration},setpts=PTS-STARTPTS,"
        f"fps=30,crop=1080:1732:0:128,scale={sw}:{sh}:flags=lanczos,format=rgba[vid];"
        f"[2:v]format=gray[msk];"
        f"[vid][msk]alphamerge[roundvid];"
        f"[0:v]format=rgba[bg];"
        f"[bg][roundvid]overlay={sx}:{sy}:shortest=1,format=yuv420p[out]"
    )
    run([
        FFMPEG, "-y",
        "-loop", "1", "-t", str(duration), "-framerate", "30", "-i", str(bg_path),
        "-i", str(clip_path),
        "-loop", "1", "-t", str(duration), "-framerate", "30", "-i", str(mask_path),
        "-filter_complex", fc, "-map", "[out]",
        "-c:v", "libx264", "-preset", "fast", "-crf", "16", "-pix_fmt", "yuv420p",
        "-r", "30", "-t", str(duration), str(out_mp4),
    ])


def build_steady_scene(img_path: Path, W: int, H: int, duration: float, out_mp4: Path):
    run([
        FFMPEG, "-y",
        "-loop", "1", "-framerate", "30", "-t", str(duration), "-i", str(img_path),
        "-vf", f"scale={W}:{H}:flags=lanczos,format=yuv420p",
        "-c:v", "libx264", "-preset", "fast", "-crf", "16", "-pix_fmt", "yuv420p",
        "-r", "30", "-t", str(duration), str(out_mp4),
    ])


def compose_locale(row: dict, modes: list[str]):
    locale = row["locale"]
    is_rtl = row.get("dir") == "rtl"
    clip_dir = CLIPS_ROOT / locale
    bg_dir = BACKDROPS_ROOT / locale
    loc_work = WORK_ROOT / locale
    loc_work.mkdir(parents=True, exist_ok=True)
    out_dir = VIDEO_OUT_ROOT / "locales" / locale
    out_dir.mkdir(parents=True, exist_ok=True)

    fade = 0.40
    segs = [("s1", 4.15), ("s2", 4.55), ("s3", 5.35), ("s4", 3.40), ("s5", 3.50), ("end", 3.45)]
    trims = {"s1": 0.15, "s2": 0.05, "s3": 0.00}

    scene_starts = [0.0]
    acc = 0.0
    for idx in range(len(segs) - 1):
        acc += segs[idx][1] - fade
        scene_starts.append(acc)
    total = scene_starts[-1] + segs[-1][1]
    end_card_settle = scene_starts[5] + fade * 0.85

    # Build locale-specific auto-synced audio track once (shared by 16:9 & 9:16!)
    scene_sfx = detect_sfx_for_clips(clip_dir, trims)
    sfx_events = []
    for idx, (key, _dur) in enumerate(segs):
        t0 = scene_starts[idx]
        for kind, local_t, gain in scene_sfx.get(key, []):
            sfx_events.append((kind, t0 + local_t, gain))
        if idx in (3, 4):
            sfx_events.append(("trans", t0, 0.90))
    wav_path = loc_work / "audio.wav"
    compose_audio_mix(total, end_card_settle, sfx_events, wav_path)

    for mode in modes:
        W, H = (1920, 1080) if mode == "land" else (1080, 1920)
        p1 = loc_work / f"{mode}_s1.mp4"
        p2 = loc_work / f"{mode}_s2.mp4"
        p3 = loc_work / f"{mode}_s3.mp4"
        p4 = loc_work / f"{mode}_s4.mp4"
        p5 = loc_work / f"{mode}_s5.mp4"
        p6 = loc_work / f"{mode}_end.mp4"

        build_live_scene(bg_dir / f"{mode}_s1.png", clip_dir / "clip_roll_light.mp4", is_rtl, mode, trims["s1"], segs[0][1], p1)
        build_live_scene(bg_dir / f"{mode}_s2.png", clip_dir / "clip_swipe_dark.mp4", is_rtl, mode, trims["s2"], segs[1][1], p2)
        build_live_scene(bg_dir / f"{mode}_s3.png", clip_dir / "clip_custom_emoji.mp4", is_rtl, mode, trims["s3"], segs[2][1], p3)

        loc_assets = LOCALIZED_DIR / "locales" / locale
        if mode == "land":
            slide3 = loc_assets / "tablet-10-landscape" / f"03-{locale}-tablet-10in-landscape-1920x1080.png"
            slide5 = loc_assets / "tablet-10-landscape" / f"05-{locale}-tablet-10in-landscape-1920x1080.png"
        else:
            slide3 = loc_assets / "phone" / f"03-{locale}-phone-1080x1920.png"
            slide5 = loc_assets / "phone" / f"05-{locale}-phone-1080x1920.png"

        build_steady_scene(slide3, W, H, segs[3][1], p4)
        build_steady_scene(slide5, W, H, segs[4][1], p5)
        build_steady_scene(bg_dir / f"{mode}_end.png", W, H, segs[5][1], p6)

        offsets = scene_starts[1:]
        transitions = ["fade", "fade", "smoothleft", "smoothleft", "fade"]
        fc_parts = []
        prev = "[0:v]"
        for idx, off in enumerate(offsets):
            nxt = f"[{idx+1}:v]"
            out_lbl = f"[v{idx+1}]" if idx < len(offsets) - 1 else "[vfinal]"
            fc_parts.append(f"{prev}{nxt}xfade=transition={transitions[idx]}:duration={fade}:offset={off:.3f}{out_lbl}")
            prev = out_lbl
        fc = ";".join(fc_parts) + f";[vfinal]fade=t=out:st={total-0.55:.3f}:d=0.55,format=yuv420p[vout]"

        out_name = f"promo-{locale}-16x9-1920x1080.mp4" if mode == "land" else f"promo-{locale}-9x16-1080x1920.mp4"
        out_mp4 = out_dir / out_name
        run([
            FFMPEG, "-y",
            "-i", str(p1), "-i", str(p2), "-i", str(p3), "-i", str(p4), "-i", str(p5), "-i", str(p6),
            "-i", str(wav_path),
            "-filter_complex", fc, "-map", "[vout]", "-map", "6:a",
            "-c:v", "libx264", "-profile:v", "high", "-level:v", "4.2",
            "-preset", "medium", "-crf", "17", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "192k", "-ar", "44100",
            "-movflags", "+faststart", "-shortest", str(out_mp4),
        ])
        mb = out_mp4.stat().st_size / (1024 * 1024)
        print(f"  [{locale}] Built {out_name} ({mb:.2f} MB)")

        # Keep top-level English default links in sync
        if locale == "en-US":
            top_name = "promo-16x9-1920x1080.mp4" if mode == "land" else "promo-9x16-1080x1920.mp4"
            shutil.copy2(out_mp4, VIDEO_OUT_ROOT / top_name)


def main() -> int:
    args = sys.argv[1:]
    modes = ["land", "vert"]
    if "--16x9-only" in args:
        modes = ["land"]
        args = [a for a in args if a != "--16x9-only"]
    elif "--9x16-only" in args:
        modes = ["vert"]
        args = [a for a in args if a != "--9x16-only"]

    i18n = json.loads((LOCALIZED_DIR / "i18n.json").read_text(encoding="utf-8"))
    targets = [r for r in i18n if not args or r["locale"] in args]
    if not targets:
        raise SystemExit("No matching locales")

    for idx, row in enumerate(targets, start=1):
        print(f"\n[{idx}/{len(targets)}] Composing {row['locale']} ({', '.join(modes)})...")
        compose_locale(row, modes)
    print(f"\nALL {len(targets)} LOCALIZED PROMO VIDEOS COMPLETE.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
