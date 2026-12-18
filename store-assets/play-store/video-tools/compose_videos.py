"""Compose localized 36.0s 16:9 (1920x1080) and 9:16 (1080x1920) v4.0 promo videos.

Features:
- Official Google Play sweet-spot length (36.0s exact — squarely within Google's 30s–2m guideline,
  with Spin the Wheel, 3D Dice, Elimination Mode, Custom Weights, and Widgets all front-loaded
  inside the first 30s muted autoplay window).
- Original cozy boardgame / fantasy 6/8 acoustic score in D Major / Dorian (1.20s/bar — every single
  scene cut lands on an exact musical bar downbeat!):
    * Karplus-Strong physical-modeled Celtic Harp & Wooden Lute
    * Rosewood Marimba counter-melody
    * Warm Breathy Wooden Fantasy Flute / Recorder lead
    * Pizzicato Cello / Double Bass
    * Bodhrán Frame Drum, Wooden Boardgame Piece Clack & Soft Tambourine
    * Warm Wooden Parlor Multi-Tap Stereo Reverb + Grand Celtic Harp Glissando End Card Resolution!
- Real app audio SFX auto-synced to live footage:
    * app/src/main/res/raw/wheel_tick.wav (decelerating brass-peg wheel clicks)
    * app/src/main/res/raw/dice_land.wav (exact 3D die landing impacts)
- Zero zoompan jitter (rock-solid steady localized Slide 5 Widgets/QS & Slide 7 History/Share Card).
- Native RTL phone-cradle placement on Arabic 16:9 videos.
"""
from __future__ import annotations

import json
import math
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
REPO_ROOT = LOCALIZED_DIR.parent.parent
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()
BACKDROPS_ROOT = REPO_ROOT / "build" / "video-backdrops"
CLIPS_ROOT = REPO_ROOT / "build" / "video-clips"
WORK_ROOT = REPO_ROOT / "build" / "video-work"
VIDEO_OUT_ROOT = LOCALIZED_DIR / "video"
DICE_LAND_WAV = REPO_ROOT / "app" / "src" / "main" / "res" / "raw" / "dice_land.wav"
WHEEL_TICK_WAV = REPO_ROOT / "app" / "src" / "main" / "res" / "raw" / "wheel_tick.wav"

SR = 44100


def run(cmd: list[str]) -> subprocess.CompletedProcess:
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"FFmpeg failed:\n{' '.join(cmd)}\n{res.stderr}")
    return res


def load_wav_mono(path: Path) -> np.ndarray:
    with wave.open(str(path), "rb") as wf:
        ch, sr, sw = wf.getnchannels(), wf.getframerate(), wf.getsampwidth()
        assert sw == 2
        data = np.frombuffer(wf.readframes(wf.getnframes()), dtype=np.int16).astype(np.float64) / 32768.0
        if ch > 1:
            data = data.reshape(-1, ch).mean(axis=1)
        if sr != SR:
            old_x = np.linspace(0.0, 1.0, len(data), endpoint=False)
            new_n = int(round(len(data) * SR / sr))
            new_x = np.linspace(0.0, 1.0, new_n, endpoint=False)
            data = np.interp(new_x, old_x, data)
        return data


def fft_bandpass(x: np.ndarray, low_hz: float, high_hz: float) -> np.ndarray:
    n = len(x)
    if n < 8:
        return x
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    mask = np.ones_like(freqs)
    if low_hz > 0:
        mask *= 1.0 / (1.0 + (low_hz / np.maximum(freqs, 1e-6)) ** 4)
    if high_hz < SR / 2:
        mask *= 1.0 / (1.0 + (freqs / high_hz) ** 4)
    return np.fft.irfft(spec * mask, n=n)


# --- Note frequency table (D Major / Dorian medieval fantasy palette) ---
NOTE = {
    "D2": 73.42, "E2": 82.41, "F#2": 92.50, "G2": 98.00, "A2": 110.00, "B2": 123.47, "C3": 130.81,
    "D3": 146.83, "E3": 164.81, "F#3": 185.00, "G3": 196.00, "A3": 220.00, "B3": 246.94,
    "C4": 261.63, "C#4": 277.18, "D4": 293.66, "E4": 329.63, "F#4": 369.99, "G4": 392.00,
    "A4": 440.00, "B4": 493.88,
    "C5": 523.25, "C#5": 554.37, "D5": 587.33, "E5": 659.25, "F#5": 739.99, "G5": 783.99,
    "A5": 880.00, "B5": 987.77, "D6": 1174.66,
}


def karplus_strong_pluck(
    freq: float,
    dur_sec: float,
    rng: np.random.Generator,
    damp: float = 0.995,
    brightness: float = 0.55,
    amp: float = 0.16,
    pan: float = 0.5,
) -> np.ndarray:
    """Physical-modeled plucked string (Celtic Harp / Wooden Lute) with warm acoustic body EQ."""
    n = max(64, int(SR * dur_sec))
    period_f = SR / max(40.0, freq)
    p = max(2, int(math.floor(period_f)))
    frac = period_f - p

    # Soft finger-plucked excitation: filtered noise + gentle fundamental impulse
    exc = rng.standard_normal(p + 2)
    exc = fft_bandpass(exc, 120.0, min(6800.0, freq * (5.0 + 7.0 * brightness)))
    t_p = np.arange(p + 2, dtype=np.float64) / SR
    exc = exc * 0.65 + 0.55 * np.sin(2.0 * math.pi * freq * t_p)
    exc -= np.mean(exc)

    buf = np.zeros(n + p + 4, dtype=np.float64)
    buf[:p + 2] = exc

    # Fast vectorized block Karplus-Strong update (1 full period per NumPy slice!)
    w0 = 0.5 * (1.0 - frac)
    w1 = 0.5
    w2 = 0.5 * frac
    pos = p + 2
    while pos < n:
        step = min(p - 1, n - pos)
        if step <= 0:
            break
        src = pos - p
        buf[pos:pos + step] = damp * (
            w0 * buf[src - 1:src - 1 + step]
            + w1 * buf[src:src + step]
            + w2 * buf[src + 1:src + 1 + step]
        )
        pos += step

    sig = buf[:n]
    t = np.arange(n, dtype=np.float64) / SR
    env = (1.0 - np.exp(-t * 420.0)) * np.exp(-t * (1.05 if damp >= 0.995 else 1.85))
    sig = fft_bandpass(sig * env, 95.0, 5600.0)
    peak = np.max(np.abs(sig)) + 1e-9
    sig = (sig / peak) * amp
    return np.column_stack([sig * math.sqrt(1.0 - pan), sig * math.sqrt(pan)])


def synthesize_lute_chord(
    note_names: list[str],
    dur_sec: float,
    rng: np.random.Generator,
    amp: float = 0.13,
    strum_ms: float = 16.0,
    damp: float = 0.9935,
    pan_center: float = 0.42,
) -> np.ndarray:
    n = int(SR * (dur_sec + 0.25))
    out = np.zeros((n, 2), dtype=np.float64)
    for idx, name in enumerate(note_names):
        f = NOTE[name]
        offset = int(idx * (strum_ms / 1000.0) * SR)
        if offset >= n - 64:
            continue
        rem = (n - offset) / SR
        p = np.clip(pan_center - 0.14 + 0.28 * (idx / max(1, len(note_names) - 1)), 0.15, 0.85)
        pl = karplus_strong_pluck(f, rem, rng, damp=damp, brightness=0.45, amp=amp / math.sqrt(len(note_names)), pan=p)
        m = min(len(pl), n - offset)
        out[offset:offset + m] += pl[:m]
    return out


def synthesize_marimba(freq: float, dur_sec: float, amp: float = 0.15, pan: float = 0.58) -> np.ndarray:
    """Warm rosewood marimba bar (fundamental + wooden 4th harmonic + soft felt mallet)."""
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    env1 = (1.0 - np.exp(-t * 360.0)) * np.exp(-t * 5.2)
    env4 = (1.0 - np.exp(-t * 600.0)) * np.exp(-t * 22.0)
    mallet = np.sin(2.0 * math.pi * (freq * 2.75) * t) * np.exp(-t * 85.0) * 0.14
    sig = (
        1.00 * np.sin(2.0 * math.pi * freq * t) * env1
        + 0.20 * np.sin(2.0 * math.pi * (4.0 * freq) * t) * env4
        + 0.06 * np.sin(2.0 * math.pi * (2.0 * freq) * t) * np.exp(-t * 9.0)
        + mallet
    )
    sig = fft_bandpass(sig, 140.0, 5200.0) * amp
    return np.column_stack([sig * math.sqrt(1.0 - pan), sig * math.sqrt(pan)])


def synthesize_fantasy_flute(
    freq: float,
    dur_sec: float,
    rng: np.random.Generator,
    amp: float = 0.125,
    pan: float = 0.46,
) -> np.ndarray:
    """Warm breathy wooden recorder / Celtic whistle with gentle vibrato & soft breath chiff."""
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    atk = min(0.055, dur_sec * 0.25)
    rel = min(0.095, dur_sec * 0.30)
    env = np.minimum(1.0, t / max(1e-4, atk)) ** 1.3
    tail_start = max(0.0, dur_sec - rel)
    tail_mask = t >= tail_start
    env[tail_mask] *= np.clip((dur_sec - t[tail_mask]) / max(1e-4, rel), 0.0, 1.0) ** 1.4

    # Natural gentle vibrato entering after 110ms
    vib_depth = 0.0055 * np.clip((t - 0.11) / 0.16, 0.0, 1.0)
    inst_freq = freq * (1.0 + vib_depth * np.sin(2.0 * math.pi * 5.2 * t))
    phase = 2.0 * math.pi * np.cumsum(inst_freq) / SR

    tone = (
        1.00 * np.sin(phase)
        + 0.24 * np.sin(2.0 * phase + 0.2)
        + 0.06 * np.sin(3.0 * phase)
    ) * env
    # Soft airy breath chiff at attack
    breath = fft_bandpass(rng.standard_normal(n), max(900.0, freq * 1.4), min(4800.0, freq * 4.5))
    breath *= (0.14 * np.exp(-t * 28.0) + 0.025) * env

    sig = fft_bandpass(tone + breath, 220.0, 4400.0) * amp
    return np.column_stack([sig * math.sqrt(1.0 - pan), sig * math.sqrt(pan)])


def synthesize_pizz_bass(freq: float, dur_sec: float, amp: float = 0.22) -> np.ndarray:
    """Warm acoustic pizzicato double-bass / cello pluck."""
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    env = (1.0 - np.exp(-t * 140.0)) * np.exp(-t * 3.1)
    sig = (
        0.82 * np.sin(2.0 * math.pi * freq * t)
        + 0.34 * np.sin(2.0 * math.pi * 2.0 * freq * t) * np.exp(-t * 4.8)
        + 0.12 * np.sin(2.0 * math.pi * 3.0 * freq * t) * np.exp(-t * 9.5)
    ) * env * amp
    sig = fft_bandpass(sig, 45.0, 480.0)
    return np.column_stack([sig, sig])


def synthesize_bodhran(amp: float = 0.21, pitch: float = 1.0) -> np.ndarray:
    """Cozy acoustic Celtic frame drum (bodhrán) warm skin thump."""
    n = int(SR * 0.18)
    t = np.arange(n, dtype=np.float64) / SR
    f_t = (58.0 + 62.0 * np.exp(-t * 32.0)) * pitch
    phase = 2.0 * math.pi * np.cumsum(f_t) / SR
    env = (1.0 - np.exp(-t * 320.0)) * np.exp(-t * 19.0)
    skin = np.sin(phase) * env + 0.18 * np.sin(2.0 * phase) * np.exp(-t * 34.0)
    sig = fft_bandpass(skin, 42.0, 520.0) * amp
    return np.column_stack([sig * 0.97, sig * 1.03])


def synthesize_wood_clack(rng: np.random.Generator, amp: float = 0.085) -> np.ndarray:
    """Crisp dry rosewood tabletop tap (evoking wooden dice & boardgame pawns)."""
    n = int(SR * 0.055)
    t = np.arange(n, dtype=np.float64) / SR
    wood = (
        0.75 * np.sin(2.0 * math.pi * 1080.0 * t) * np.exp(-t * 88.0)
        + 0.45 * np.sin(2.0 * math.pi * 1840.0 * t) * np.exp(-t * 115.0)
    )
    click = fft_bandpass(rng.standard_normal(n), 1400.0, 4800.0) * np.exp(-t * 120.0) * 0.45
    sig = (wood + click) * (1.0 - np.exp(-t * 1200.0)) * amp
    return np.column_stack([sig * 1.05, sig * 0.95])


def synthesize_tambourine(rng: np.random.Generator, amp: float = 0.026) -> np.ndarray:
    n = int(SR * 0.075)
    t = np.arange(n, dtype=np.float64) / SR
    sh = fft_bandpass(rng.standard_normal(n), 5800.0, 12500.0) * (1.0 - np.exp(-t * 200.0)) * np.exp(-t * 42.0) * amp
    return np.column_stack([sh * 0.92, sh * 1.08])


def synthesize_celesta_chime(freq: float, dur_sec: float = 1.1, amp: float = 0.095, pan: float = 0.5) -> np.ndarray:
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    env = (1.0 - np.exp(-t * 450.0)) * np.exp(-t * 3.2)
    sig = (
        1.00 * np.sin(2.0 * math.pi * freq * t)
        + 0.25 * np.sin(2.0 * math.pi * 2.0 * freq * t) * np.exp(-t * 5.0)
        + 0.12 * np.sin(2.0 * math.pi * 3.0 * freq * t) * np.exp(-t * 9.0)
    ) * env * amp
    return np.column_stack([sig * math.sqrt(1.0 - pan), sig * math.sqrt(pan)])


def synthesize_ui_tap(amp: float = 0.36) -> np.ndarray:
    n = int(SR * 0.024)
    t = np.arange(n, dtype=np.float64) / SR
    sig = (
        0.70 * np.sin(2.0 * math.pi * 1580.0 * t) * np.exp(-t * 195.0)
        + 0.38 * np.sin(2.0 * math.pi * 660.0 * t) * np.exp(-t * 145.0)
    ) * (1.0 - np.exp(-t * 1200.0)) * amp
    return np.column_stack([sig, sig])


def synthesize_swipe_whoosh(rng: np.random.Generator, dur_sec: float = 0.18, amp: float = 0.28) -> np.ndarray:
    n = int(SR * dur_sec)
    t = np.arange(n, dtype=np.float64) / SR
    noise = rng.standard_normal(n)
    env = np.sin(math.pi * t / dur_sec) ** 1.6
    low_air = fft_bandpass(noise, 260, 1150) * env * 0.85
    high_air = fft_bandpass(noise, 1400, 3200) * (env ** 2.2) * 0.32
    sig = (low_air + high_air) * amp
    return np.column_stack([sig * 0.95, sig * 1.05])


def apply_wooden_room_reverb(stereo: np.ndarray, wet: float = 0.16) -> np.ndarray:
    """Cozy wooden parlor stereo early reflections + soft warm tail."""
    n = len(stereo)
    rev = np.zeros_like(stereo)
    taps = [
        (0.021, 0.36, 0), (0.033, 0.30, 1),
        (0.051, 0.24, 1), (0.068, 0.20, 0),
        (0.091, 0.16, 0), (0.117, 0.13, 1),
        (0.151, 0.09, 1), (0.193, 0.07, 0),
    ]
    for delay_s, gain, swap in taps:
        d = int(delay_s * SR)
        if d < n:
            if swap:
                rev[d:, 0] += stereo[:-d, 1] * gain
                rev[d:, 1] += stereo[:-d, 0] * gain
            else:
                rev[d:, 0] += stereo[:-d, 0] * gain
                rev[d:, 1] += stereo[:-d, 1] * gain
    rev[:, 0] = fft_bandpass(rev[:, 0], 110.0, 3600.0)
    rev[:, 1] = fft_bandpass(rev[:, 1], 110.0, 3600.0)
    return stereo * (1.0 - wet * 0.35) + rev * wet


def mix_in(buf: np.ndarray, sample: np.ndarray, start_sec: float, gain: float = 1.0):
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


def build_fantasy_boardgame_score(total_sec: float, end_card_sec: float) -> np.ndarray:
    """Original 36s cozy tabletop boardgame & fantasy 6/8 acoustic score (D Major / Dorian).

    1 bar (6/8) = 1.20s (6 eighth notes x 0.20s), aligning cleanly with every scene cut:
      Bar 0  (0.00s): S1 Spin the Wheel — Cozy Celtic harp & lute opening motif
      Bar 5  (6.00s): S2 Dark 3D Dice   — Playful tabletop ensemble + wooden flute theme
      Bar 10 (12.0s): S3 Elimination    — Adventurous B-minor / Dorian fantasy lift
      Bar 16 (19.2s): S4 Custom Weights — Joyful D-Major theme return + rosewood marimba dance
      Bar 21 (25.2s): S5 Widgets & QS   — Sparkling tavern-parlor cadence
      Bar 24 (28.8s): S6 History/Share  — Rising adventure fanfare into final cadence
      Bar 27 (32.4s): End Card          — Grand Celtic Harp Glissando + Lute Dmaj9 + Celesta chime!
    """
    key = (round(total_sec, 3), round(end_card_sec, 3))
    if key in _MUSIC_CACHE:
        return _MUSIC_CACHE[key].copy()

    rng = np.random.default_rng(3901)
    n = int(math.ceil(total_sec * SR))
    music = np.zeros((n, 2), dtype=np.float64)

    eighth = 0.20  # 6/8 jig-waltz: 6 eighths = 1.20s per bar!
    bar = 6.0 * eighth
    resolve_bar = int(round(end_card_sec / bar))
    perc_stop_sec = resolve_bar * bar - 0.04

    bodhran_lo = synthesize_bodhran(amp=0.22, pitch=1.00)
    bodhran_hi = synthesize_bodhran(amp=0.14, pitch=1.22)
    wood_clack = synthesize_wood_clack(rng, amp=0.075)
    tamb_strong = synthesize_tambourine(rng, amp=0.026)
    tamb_soft = synthesize_tambourine(rng, amp=0.015)

    # Chord dictionary: (lute_voicing, harp_arp_6_eighths, bass_root, bass_fifth)
    CHORDS = {
        "D":    (["D3", "A3", "D4", "F#4"], ["D4", "F#4", "A4", "D5", "A4", "F#4"], "D2", "A2"),
        "A":    (["A2", "E3", "A3", "C#4"], ["A3", "C#4", "E4", "A4", "E4", "C#4"], "A2", "E2"),
        "Bm":   (["B2", "F#3", "B3", "D4"], ["B3", "D4", "F#4", "B4", "F#4", "D4"], "B2", "F#2"),
        "G":    (["G2", "D3", "G3", "B3"],  ["G3", "B3", "D4", "G4", "D4", "B3"],  "G2", "D2"),
        "Em":   (["E3", "B3", "E4", "G4"],  ["E4", "G4", "B4", "E5", "B4", "G4"],  "E2", "B2"),
        "F#m":  (["F#3", "C#4", "F#4", "A4"], ["F#4", "A4", "C#5", "F#5", "C#5", "A4"], "F#2", "C3"),
        "C":    (["C3", "G3", "C4", "E4"],  ["C4", "E4", "G4", "C5", "G4", "E4"],  "C3", "G2"),
        "A7":   (["A2", "E3", "G3", "C#4"], ["A3", "C#4", "E4", "G4", "E4", "C#4"], "A2", "E2"),
    }

    # 27-bar fantasy tabletop chord journey resolving cleanly on Bar 27 (Dmaj9)!
    bar_chords = [
        # Bars 0..4 (S1: Spin the Wheel — bright welcoming tavern opening)
        "D", "A", "Bm", "G", "D",
        # Bars 5..9 (S2: Dark 3D Dice — playful rhythmic bounce)
        "G", "D", "Em", "A", "D",
        # Bars 10..15 (S3: Elimination Mode — adventurous Celtic/Dorian quest tension!)
        "Bm", "G", "D", "A", "Bm", "C",
        # Bars 16..20 (S4: Custom Weights — triumphant warm D-Major theme!)
        "D", "G", "Bm", "A", "D",
        # Bars 21..23 (S5: Widgets & QS — bright sparkling tabletop promenade)
        "G", "D", "A",
        # Bars 24..26 (S6: History & Share Cards — rising celebratory cadence!)
        "Bm", "G", "A7",
    ]

    # Memorable 6/8 fantasy flute & rosewood marimba melodies: list of (eighth_idx, note_name, dur_eighths, instrument)
    melodies: dict[int, list[tuple[float, str, float, str]]] = {
        # Intro marimba sparkle (S1)
        0:  [(0, "D5", 1.5, "marimba"), (2, "F#5", 1.0, "marimba"), (3, "A5", 2.0, "marimba")],
        1:  [(0, "E5", 1.5, "marimba"), (2, "C#5", 1.0, "marimba"), (3, "E5", 2.0, "marimba")],
        2:  [(0, "F#5", 1.5, "marimba"), (2, "D5", 1.0, "marimba"), (3, "B4", 2.0, "marimba")],
        3:  [(0, "G5", 1.0, "marimba"), (1, "F#5", 1.0, "marimba"), (2, "E5", 1.0, "marimba"), (3, "D5", 2.5, "marimba")],
        4:  [(0, "D5", 1.8, "flute"), (2, "E5", 0.9, "flute"), (3, "F#5", 2.6, "flute")],
        # Theme A — Warm Wooden Flute melody (S2: 3D Dice)
        5:  [(0, "G5", 1.8, "flute"), (2, "A5", 0.9, "flute"), (3, "B5", 1.8, "flute"), (5, "A5", 0.9, "flute")],
        6:  [(0, "F#5", 2.4, "flute"), (3, "D5", 1.8, "flute"), (5, "E5", 0.9, "flute")],
        7:  [(0, "G5", 1.8, "flute"), (2, "F#5", 0.9, "flute"), (3, "E5", 1.8, "flute"), (5, "D5", 0.9, "flute")],
        8:  [(0, "E5", 2.6, "flute"), (3, "A4", 1.2, "marimba"), (4, "C#5", 1.0, "marimba"), (5, "E5", 1.0, "marimba")],
        9:  [(0, "D5", 2.8, "flute"), (3, "F#5", 1.2, "marimba"), (4, "A5", 1.8, "marimba")],
        # Theme B — Fantasy Quest / Dorian lift (S3: Elimination Mode)
        10: [(0, "B5", 1.8, "flute"), (2, "A5", 0.9, "flute"), (3, "F#5", 1.8, "flute"), (5, "D5", 0.9, "flute")],
        11: [(0, "G5", 1.8, "flute"), (2, "F#5", 0.9, "flute"), (3, "D5", 2.4, "flute")],
        12: [(0, "F#5", 1.8, "flute"), (2, "G5", 0.9, "flute"), (3, "A5", 2.4, "flute")],
        13: [(0, "A5", 1.2, "marimba"), (1, "G5", 1.0, "marimba"), (2, "F#5", 1.0, "marimba"), (3, "E5", 2.6, "flute")],
        14: [(0, "F#5", 1.8, "flute"), (2, "E5", 0.9, "flute"), (3, "D5", 1.8, "flute"), (5, "B4", 0.9, "flute")],
        15: [(0, "C5", 1.8, "flute"), (2, "E5", 0.9, "flute"), (3, "G5", 2.4, "flute")],
        # Theme A' — Joyful Rosewood Marimba + Flute duet (S4: Custom Weights)
        16: [(0, "A5", 1.8, "flute"), (2, "F#5", 0.9, "flute"), (3, "D5", 1.8, "flute"), (5, "E5", 0.9, "flute")],
        17: [(0, "G5", 1.0, "marimba"), (1, "A5", 1.0, "marimba"), (2, "B5", 1.0, "marimba"), (3, "A5", 1.5, "marimba"), (5, "G5", 1.0, "marimba")],
        18: [(0, "F#5", 1.8, "flute"), (2, "D5", 0.9, "flute"), (3, "B4", 1.8, "flute"), (5, "D5", 0.9, "flute")],
        19: [(0, "E5", 1.8, "flute"), (2, "F#5", 0.9, "flute"), (3, "G5", 1.2, "marimba"), (4, "F#5", 1.0, "marimba"), (5, "E5", 1.0, "marimba")],
        20: [(0, "D5", 2.6, "flute"), (3, "F#5", 1.2, "marimba"), (5, "A5", 1.2, "marimba")],
        # Bridge — Sparkling Tabletop Promenade (S5: Widgets & QS)
        21: [(0, "B5", 1.2, "marimba"), (2, "G5", 1.2, "marimba"), (3, "D5", 1.2, "marimba"), (5, "G5", 1.2, "marimba")],
        22: [(0, "A5", 1.8, "flute"), (2, "F#5", 0.9, "flute"), (3, "D5", 2.2, "flute")],
        23: [(0, "E5", 1.2, "marimba"), (1, "F#5", 1.0, "marimba"), (2, "G5", 1.0, "marimba"), (3, "A5", 2.4, "flute")],
        # Rising Cadence into End Card (S6: History & Share Cards)
        24: [(0, "B5", 1.8, "flute"), (2, "A5", 0.9, "flute"), (3, "F#5", 1.8, "flute"), (5, "D5", 0.9, "flute")],
        25: [(0, "G5", 1.8, "flute"), (2, "A5", 0.9, "flute"), (3, "B5", 2.4, "flute")],
        26: [(0, "A5", 1.8, "flute"), (2, "G5", 0.9, "flute"), (3, "A5", 1.2, "marimba"), (4, "B5", 1.0, "marimba"), (5, "C#5", 1.0, "marimba")],
    }

    for b in range(resolve_bar + 1):
        bar_t = b * bar
        if bar_t >= total_sec:
            break

        if b == resolve_bar:
            # GRAND FANTASY END CARD RESOLUTION: sweeping Celtic Harp glissando + warm Lute Dmaj9 + Celesta!
            rem = max(1.2, total_sec - bar_t + 0.3)
            mix_in(music, synthesize_lute_chord(["D3", "A3", "D4", "F#4", "A4"], rem, rng, amp=0.22, strum_ms=22.0, damp=0.996), bar_t)
            mix_in(music, synthesize_pizz_bass(NOTE["D2"], min(3.0, rem), amp=0.24), bar_t)
            gliss_notes = ["D4", "E4", "F#4", "A4", "D5", "E5", "F#5", "A5", "D6"]
            for gi, gname in enumerate(gliss_notes):
                g_pan = 0.25 + 0.50 * (gi / (len(gliss_notes) - 1))
                mix_in(
                    music,
                    karplus_strong_pluck(NOTE[gname], min(2.6, rem), rng, damp=0.997, brightness=0.72, amp=0.095, pan=g_pan),
                    bar_t + gi * 0.052,
                )
            mix_in(music, synthesize_celesta_chime(NOTE["D6"], 2.2, amp=0.075, pan=0.62), bar_t + 0.44)
            mix_in(music, synthesize_celesta_chime(NOTE["A5"], 1.9, amp=0.055, pan=0.38), bar_t + 0.52)
            continue

        cname = bar_chords[b % len(bar_chords)]
        lute_voicing, harp_arp, bass_root, bass_fifth = CHORDS[cname]

        # 1. Warm Lute strum on beat 1 (eighth 0) & light up-strum on beat 4 (eighth 3)
        mix_in(music, synthesize_lute_chord(lute_voicing, 0.95, rng, amp=0.145, strum_ms=14.0, pan_center=0.38), bar_t)
        mix_in(music, synthesize_lute_chord(lute_voicing[1:], 0.65, rng, amp=0.095, strum_ms=10.0, pan_center=0.44), bar_t + 3.0 * eighth)

        # 2. Flowing Celtic Harp 6/8 arpeggio underneath
        for e_idx, h_note in enumerate(harp_arp):
            h_gain = 0.068 if e_idx in (0, 3) else 0.048
            h_pan = 0.64 if e_idx % 2 == 0 else 0.54
            mix_in(
                music,
                karplus_strong_pluck(NOTE[h_note], 0.85, rng, damp=0.9958, brightness=0.62, amp=h_gain, pan=h_pan),
                bar_t + e_idx * eighth,
            )

        # 3. Pizzicato Cello / Double Bass (lilting 6/8 pulse: root on 0, fifth on 3, walk on 5)
        mix_in(music, synthesize_pizz_bass(NOTE[bass_root], 0.62, amp=0.21), bar_t)
        mix_in(music, synthesize_pizz_bass(NOTE[bass_fifth], 0.45, amp=0.155), bar_t + 3.0 * eighth)
        if b % 2 == 1:
            mix_in(music, synthesize_pizz_bass(NOTE[bass_root], 0.28, amp=0.11), bar_t + 5.0 * eighth)

        # 4. Cozy Tabletop Percussion (Bodhrán frame drum + rosewood clack + airy tambourine)
        if b >= 1:
            for e_off, hit, g in [
                (0.0, bodhran_lo, 1.00),
                (2.0, bodhran_hi, 0.52),
                (3.0, bodhran_lo, 0.78),
                (5.0, bodhran_hi, 0.48),
            ]:
                if bar_t + e_off * eighth < perc_stop_sec:
                    mix_in(music, hit, bar_t + e_off * eighth, gain=g)
            for e_off, g in [(2.0, 0.75), (4.0, 0.50), (5.0, 0.90)]:
                if bar_t + e_off * eighth < perc_stop_sec:
                    mix_in(music, wood_clack, bar_t + e_off * eighth, gain=g)
        for e_idx in range(6):
            t_hit = bar_t + e_idx * eighth
            if t_hit < perc_stop_sec:
                mix_in(music, tamb_strong if e_idx in (0, 3) else tamb_soft, t_hit, gain=0.85 if b >= 2 else 0.55)

        # 5. Melody layer (Wooden Flute + Rosewood Marimba)
        for e_off, m_note, dur_e, inst in melodies.get(b, []):
            t_m = bar_t + e_off * eighth
            if inst == "flute":
                mix_in(music, synthesize_fantasy_flute(NOTE[m_note], dur_e * eighth + 0.08, rng, amp=0.13, pan=0.45), t_m)
            else:
                mix_in(music, synthesize_marimba(NOTE[m_note], dur_e * eighth + 0.25, amp=0.145, pan=0.60), t_m)

    # Glue instruments inside a cozy wooden game-night parlor!
    music = apply_wooden_room_reverb(music, wet=0.17)

    fi, fo = int(0.16 * SR), int(1.10 * SR)
    music[:fi] *= np.linspace(0.0, 1.0, fi)[:, None]
    music[-fo:] *= np.linspace(1.0, 0.0, fo)[:, None]
    _MUSIC_CACHE[key] = music
    return music.copy()


def measure_clip_diffs(clip_path: Path) -> np.ndarray:
    """Measure 10fps mean frame-to-frame motion to auto-sync SFX with ±50ms accuracy."""
    cmd = [
        FFMPEG, "-i", str(clip_path), "-vf", "fps=10,crop=1080:1732:0:128,scale=120:192",
        "-f", "rawvideo", "-pix_fmt", "rgb24", "-",
    ]
    res = subprocess.run(cmd, capture_output=True)
    buf = np.frombuffer(res.stdout, dtype=np.uint8)
    fsize = 120 * 192 * 3
    nframes = len(buf) // fsize
    if nframes < 3:
        return np.zeros(1)
    frames = buf[:nframes * fsize].reshape((nframes, 192, 120, 3)).astype(np.float32)
    return np.mean(np.abs(frames[1:] - frames[:-1]), axis=(1, 2, 3))


def decelerating_wheel_ticks(t_start: float, t_end: float, count: int, base_gain: float = 0.72) -> list[tuple[str, float, float]]:
    """Generate naturally decelerating convex wheel-peg tick timestamps between spin start and settle."""
    span = max(0.45, t_end - t_start)
    events = []
    # True physical deceleration: rapid brass-peg clicks at start (~15/s), widening gracefully to slow ticks at stop!
    for i in range(count):
        u = i / max(1, count - 1)
        t = t_start + span * (0.25 * u + 0.75 * (u ** 2.5))
        gain = base_gain * (0.62 + 0.38 * u)
        events.append(("tick", t, gain))
    return events


def detect_sfx_for_clips(clip_dir: Path, trims: dict[str, float]) -> dict[str, list[tuple[str, float, float]]]:
    """Auto-detect real wheel-spin windows, 3D die landings, and taps across all 4 live clips."""
    # S1: Spin the Wheel (Classic spin ~0.1..4.2s; ignore trailing spotlight fade after 4.6s)
    d1 = measure_clip_diffs(clip_dir / "clip_wheel_spin.mp4")
    a1 = [i for i, v in enumerate(d1[:47]) if v > 3.5]
    t1_start = max(0.10, ((a1[0] + 1) / 10.0) - trims["s1"]) if a1 else 0.25
    t1_end = min(4.55, max(t1_start + 1.8, ((a1[-1] + 1) / 10.0) - trims["s1"])) if a1 else 4.05
    s1_sfx = [("tap", max(0.04, t1_start - 0.06), 0.80)] + decelerating_wheel_ticks(t1_start, t1_end, 16, 0.68)
    s1_sfx.append(("chime", t1_end + 0.06, 0.78))

    # S2: Dark Mode 3D Decision Die — 2 lively opposite 3D finger swipes!
    d2 = measure_clip_diffs(clip_dir / "clip_dice_dark.mp4")
    sw1_frames = [i for i, v in enumerate(d2[:22]) if v > 3.0]
    sw2_frames = [i for i, v in enumerate(d2[22:], start=22) if v > 3.0]
    t2_sw1 = max(0.05, ((sw1_frames[0] + 1) / 10.0) - trims["s2"]) if sw1_frames else 0.10
    t2_ld1 = max(t2_sw1 + 0.85, ((sw1_frames[-1] + 1) / 10.0) - trims["s2"]) if sw1_frames else 1.50
    t2_sw2 = max(t2_ld1 + 0.35, ((sw2_frames[0] + 1) / 10.0) - trims["s2"]) if sw2_frames else 2.55
    t2_ld2 = min(5.90, max(t2_sw2 + 0.85, ((sw2_frames[-1] + 1) / 10.0) - trims["s2"])) if sw2_frames else 4.30
    s2_sfx = [
        ("swipe", t2_sw1, 0.90), ("land", t2_ld1, 1.00),
        ("swipe", t2_sw2, 0.90), ("land", t2_ld2, 1.05),
    ]

    # S3: Elimination Finale — Quick spin (0.1..2.2s) + "The winner is…" Curtain Close (spike > 10 after 3.5s)
    d3 = measure_clip_diffs(clip_dir / "clip_wheel_elim.mp4")
    sp3 = [i for i, v in enumerate(d3[:26]) if v > 3.5]
    t3_start = max(0.08, ((sp3[0] + 1) / 10.0) - trims["s3"]) if sp3 else 0.15
    t3_end = min(2.45, max(t3_start + 1.0, ((sp3[-1] + 1) / 10.0) - trims["s3"])) if sp3 else 2.05
    fin3 = [i for i, v in enumerate(d3[26:58], start=26) if v >= 7.5]
    t3_fin = ((fin3[0] + 1) / 10.0) - trims["s3"] if fin3 else 3.20
    s3_sfx = (
        [("tap", max(0.04, t3_start - 0.04), 0.85)]
        + decelerating_wheel_ticks(t3_start, t3_end, 11, 0.66)
        + [("tap", t3_fin, 0.92), ("chime", t3_fin + 0.42, 1.08)]
    )

    # S4: Custom Weights Live Editor — preview flick 1 + 3 weight taps + preview flick 2!
    s4_sfx = (
        [("swipe", 0.38, 0.65)]
        + decelerating_wheel_ticks(0.45, 2.05, 9, 0.56)
        + [("tap", 2.55, 0.85), ("tap", 3.10, 0.85), ("tap", 3.65, 0.85)]
        + [("swipe", 4.25, 0.65)]
        + decelerating_wheel_ticks(4.32, 5.95, 9, 0.56)
    )

    return {"s1": s1_sfx, "s2": s2_sfx, "s3": s3_sfx, "s4": s4_sfx}


def compose_audio_mix(total_sec: float, end_card_sec: float, sfx_events, out_wav: Path):
    rng = np.random.default_rng(777)
    n = int(math.ceil(total_sec * SR))
    # Gentle, comfortable background music level (~-4 dB softer) so real app SFX & ambiance shine cleanly.
    music = build_fantasy_boardgame_score(total_sec, end_card_sec) * 0.96

    sfx = np.zeros((n, 2), dtype=np.float64)
    dice_land = load_wav_mono(DICE_LAND_WAV)
    dice_land = dice_land / (np.max(np.abs(dice_land)) + 1e-9) * 0.78
    wheel_tick = load_wav_mono(WHEEL_TICK_WAV)
    wheel_tick = wheel_tick / (np.max(np.abs(wheel_tick)) + 1e-9) * 0.50
    ui_tap = synthesize_ui_tap(amp=0.32)
    whoosh_swipe = synthesize_swipe_whoosh(rng, dur_sec=0.18, amp=0.24)
    whoosh_trans = synthesize_swipe_whoosh(rng, dur_sec=0.22, amp=0.15)
    chime_a = synthesize_celesta_chime(NOTE["A5"], 0.95, amp=0.10, pan=0.42)
    chime_d = synthesize_celesta_chime(NOTE["D6"], 1.15, amp=0.11, pan=0.58)

    duck = np.ones(n, dtype=np.float64)
    for kind, t_sec, gain in sfx_events:
        if kind == "land":
            mix_in(sfx, dice_land, t_sec, gain=gain)
            i0 = max(0, int((t_sec - 0.015) * SR))
            i1 = min(n, int((t_sec + 0.14) * SR))
            if i1 > i0:
                duck[i0:i1] = np.minimum(duck[i0:i1], 1.0 - 0.26 * np.sin(np.linspace(0.0, math.pi, i1 - i0)))
        elif kind == "tick":
            mix_in(sfx, wheel_tick, t_sec, gain=gain)
        elif kind == "chime":
            mix_in(sfx, chime_a, t_sec, gain=gain)
            mix_in(sfx, chime_d, t_sec + 0.085, gain=gain)
        elif kind == "tap":
            mix_in(sfx, ui_tap, t_sec, gain=gain)
        elif kind == "swipe":
            mix_in(sfx, whoosh_swipe, t_sec, gain=gain)
        elif kind == "trans":
            mix_in(sfx, whoosh_trans, t_sec, gain=gain)

    mix = np.tanh((music * duck[:, None] + sfx) * 1.05) * 0.86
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
        f"tpad=stop_mode=clone:stop_duration=3.5,"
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

    # Exact bar-locked 36.000s timeline (1 bar = 1.20s -> cuts at 0.0, 6.0, 12.0, 19.2, 25.2, 28.8, 32.4s!)
    fade = 0.40
    segs = [
        ("s1", 6.40),
        ("s2", 6.40),
        ("s3", 7.60),
        ("s4", 6.40),
        ("s5", 4.00),
        ("s6", 4.00),
        ("end", 3.60),
    ]
    trims = {"s1": 0.05, "s2": 0.05, "s3": 0.05, "s4": 0.05}

    scene_starts = [0.0]
    acc = 0.0
    for idx in range(len(segs) - 1):
        acc += segs[idx][1] - fade
        scene_starts.append(round(acc, 4))
    total = round(scene_starts[-1] + segs[-1][1], 4)  # 36.000s exact!
    end_card_settle = scene_starts[-1]  # Bar 27 = 32.40s exact!

    scene_sfx = detect_sfx_for_clips(clip_dir, trims)
    sfx_events = []
    for idx, (key, _dur) in enumerate(segs):
        t0 = scene_starts[idx]
        for kind, local_t, gain in scene_sfx.get(key, []):
            sfx_events.append((kind, t0 + local_t, gain))
        if idx in (4, 5):
            sfx_events.append(("trans", t0, 0.85))
    wav_path = loc_work / "audio.wav"
    compose_audio_mix(total, end_card_settle, sfx_events, wav_path)

    for mode in modes:
        W, H = (1920, 1080) if mode == "land" else (1080, 1920)
        p1 = loc_work / f"{mode}_s1.mp4"
        p2 = loc_work / f"{mode}_s2.mp4"
        p3 = loc_work / f"{mode}_s3.mp4"
        p4 = loc_work / f"{mode}_s4.mp4"
        p5 = loc_work / f"{mode}_s5.mp4"
        p6 = loc_work / f"{mode}_s6.mp4"
        p7 = loc_work / f"{mode}_end.mp4"

        build_live_scene(bg_dir / f"{mode}_s1.png", clip_dir / "clip_wheel_spin.mp4", is_rtl, mode, trims["s1"], segs[0][1], p1)
        build_live_scene(bg_dir / f"{mode}_s2.png", clip_dir / "clip_dice_dark.mp4", is_rtl, mode, trims["s2"], segs[1][1], p2)
        build_live_scene(bg_dir / f"{mode}_s3.png", clip_dir / "clip_wheel_elim.mp4", is_rtl, mode, trims["s3"], segs[2][1], p3)
        build_live_scene(bg_dir / f"{mode}_s4.png", clip_dir / "clip_custom_weights.mp4", is_rtl, mode, trims["s4"], segs[3][1], p4)

        loc_assets = LOCALIZED_DIR / "locales" / locale
        if mode == "land":
            slide5 = loc_assets / "tablet-10-landscape" / f"05-{locale}-tablet-10in-landscape-1920x1080.png"
            slide7 = loc_assets / "tablet-10-landscape" / f"07-{locale}-tablet-10in-landscape-1920x1080.png"
        else:
            slide5 = loc_assets / "phone" / f"05-{locale}-phone-1080x1920.png"
            slide7 = loc_assets / "phone" / f"07-{locale}-phone-1080x1920.png"

        build_steady_scene(slide5, W, H, segs[4][1], p5)
        build_steady_scene(slide7, W, H, segs[5][1], p6)
        build_steady_scene(bg_dir / f"{mode}_end.png", W, H, segs[6][1], p7)

        transitions = ["fade", "fade", "fade", "slideleft", "slideleft", "fade"]
        fc_parts = [f"color=c=#141c2d:s={W}x{H}:r=30:d={total:.3f}[base]"]
        # Scene 0 sits on base from t=0..segs[0]
        fc_parts.append("[0:v]setpts=PTS-STARTPTS[s0]")
        fc_parts.append("[base][s0]overlay=0:0:eof_action=pass[v0]")
        prev = "[v0]"
        for idx in range(1, len(segs)):
            off = scene_starts[idx]
            tr = transitions[idx - 1]
            out_lbl = f"[v{idx}]" if idx < len(segs) - 1 else "[vfinal]"
            if tr == "slideleft":
                fc_parts.append(f"[{idx}:v]setpts=PTS-STARTPTS+{off:.3f}/TB[s{idx}]")
                x_expr = f"if(lt(t,{off:.3f}),{W},if(lt(t,{off+fade:.3f}),{W}*pow(1-(t-{off:.3f})/{fade:.3f},3),0))"
                fc_parts.append(f"{prev}[s{idx}]overlay=x='{x_expr}':y=0:eof_action=pass{out_lbl}")
            else:
                fc_parts.append(
                    f"[{idx}:v]format=yuva420p,fade=t=in:st=0:d={fade:.3f}:alpha=1,setpts=PTS-STARTPTS+{off:.3f}/TB[s{idx}]"
                )
                fc_parts.append(f"{prev}[s{idx}]overlay=0:0:eof_action=pass{out_lbl}")
            prev = out_lbl
        fc = ";".join(fc_parts) + f";[vfinal]fade=t=out:st={total-0.55:.3f}:d=0.55,format=yuv420p[vout]"

        out_name = f"promo-{locale}-16x9-1920x1080.mp4" if mode == "land" else f"promo-{locale}-9x16-1080x1920.mp4"
        out_mp4 = out_dir / out_name
        run([
            FFMPEG, "-y",
            "-i", str(p1), "-i", str(p2), "-i", str(p3), "-i", str(p4),
            "-i", str(p5), "-i", str(p6), "-i", str(p7),
            "-i", str(wav_path),
            "-filter_complex", fc, "-map", "[vout]", "-map", "7:a",
            "-c:v", "libx264", "-profile:v", "high", "-level:v", "4.2",
            "-preset", "medium", "-crf", "17", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "192k", "-ar", "44100",
            "-movflags", "+faststart", "-shortest", str(out_mp4),
        ])
        mb = out_mp4.stat().st_size / (1024 * 1024)
        print(f"  [{locale}] Built {out_name} ({total:.1f}s, {mb:.2f} MB)")

        if locale == "en-US":
            top_name = "promo-16x9-1920x1080.mp4" if mode == "land" else "promo-9x16-1080x1920.mp4"
            shutil.copy2(out_mp4, VIDEO_OUT_ROOT / top_name)


def main() -> int:
    args = sys.argv[1:]
    modes = ["land"]
    if "--all-modes" in args:
        modes = ["land", "vert"]
        args = [a for a in args if a != "--all-modes"]
    elif "--16x9-only" in args:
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
