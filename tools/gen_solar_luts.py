#!/usr/bin/env python3
"""Marktime original procedural 3D LUT generator - Solar Altitude Series (MIT / CC0).

Deterministic, original math, no third-party LUT data or photographs sampled.
All operations stay in the sRGB-encoded display domain [0, 1], the same domain
the Android reference (LutMath.kt) and GLSL grader operate in.

Per-look analytic pipeline
  exposure / white-balance gains
  -> per-channel lift / gamma / gain
  -> smooth, endpoint-anchored logistic tone curve (contrast)
  -> luma-masked shadow / midtone / highlight split-toning
  -> Rec.709 luma saturation + low-chroma-weighted vibrance
  -> HSV hue-band selective saturation / value / hue shift
  -> C1 cubic highlight shoulder (cream roll-off, keeps 1 -> 1)
  -> final clamp to [0, 1]

Output: Adobe .cube, LUT_3D_SIZE 33, DOMAIN_MIN 0 0 0, DOMAIN_MAX 1 1 1,
BLUE outer loop / GREEN middle / RED inner (R changes fastest), 6 decimals.
"""

from __future__ import annotations

import sys
from pathlib import Path

import numpy as np

SIZE = 33
HERE = Path(__file__).resolve().parent
LUT_DIR = HERE.parent / "app" / "src" / "main" / "assets" / "luts"

LUMA = np.array([0.2126, 0.7152, 0.0722], dtype=np.float64)

# ---------------------------------------------------------------------------
# Eight sun-altitude looks (order matters: 1 -> 8 is the UI order)
# ---------------------------------------------------------------------------
LOOKS = [
    {
        "file": "solar_01_dawn.cube",
        "id": "solar_01_dawn",
        "title": "Solar 01 Dawn - Solar Altitude -6 deg",
        "cn": "清晨微光",
        "grid_en": "DAWN · -6°",
        "grid_note": "冷青蓝晨雾 · 微玫瑰金高光",
        "subtitle": "DAWN · -6° · 清透青蓝薄雾 · 玫瑰金高光",
        "vignette": 0.04,
        "grain": 0.012,
        "notes": "Civil blue hour: airy lifted cyan/indigo shadows and mids, soft low contrast, "
                 "a barely-there rose-gold highlight kiss. Light, clean, not a blue filter.",
        "math": {
            "exposure": 1.105, "wb": (0.97, 1.01, 1.03),
            "lift": (0.042, 0.052, 0.068), "gamma": (1.00, 1.05, 1.035), "gain": (0.978, 0.988, 0.987),
            "contrast": 1.9, "pivot": 0.45,
            "shadow": (-0.030, 0.030, 0.042), "mid": (-0.028, 0.028, 0.028),
            "high": (0.078, 0.020, 0.028),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 1.02, "vibrance": 1.16,
            "bands": [
                (190, 80, 1.38, 1.03, 0), (165, 45, 1.22, 1.03, 0),
                (230, 35, 1.06, 1.02, 0), (30, 42, 0.95, 1.02, 0),
                (120, 60, 0.95, 1.00, 0), (55, 40, 0.95, 1.02, 0),
                (0, 22, 0.90, 1.00, 0),
            ],
            "roll_knee": 0.68,
            "post_high": (0.0, -0.028, -0.022),
        },
    },
    {
        "file": "solar_02_sunrise.cube",
        "id": "solar_02_sunrise",
        "title": "Solar 02 Sunrise - Solar Altitude +1 deg",
        "cn": "破晓日出",
        "grid_en": "SUNRISE · +1°",
        "grid_note": "金琥珀高光 · 蜜桃珊瑚中调",
        "subtitle": "SUNRISE · +1° · 金琥珀高光 · 蜜桃珊瑚中调",
        "vignette": 0.05,
        "grain": 0.010,
        "notes": "First gold light: amber highlights, peach-coral mids, cyan-grey soft shadows, "
                 "warm lifted blacks and warm luminous skin.",
        "math": {
            "exposure": 1.055, "wb": (1.075, 0.995, 0.925),
            "lift": (0.048, 0.038, 0.036), "gamma": (1.085, 1.025, 0.94), "gain": (1.0, 0.988, 0.94),
            "contrast": 3.2, "pivot": 0.46,
            "shadow": (-0.028, 0.014, 0.034), "mid": (0.050, 0.004, -0.002),
            "high": (0.070, 0.022, -0.015),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 1.09, "vibrance": 1.13,
            "bands": [
                (18, 30, 1.24, 1.05, -2), (5, 25, 1.12, 1.04, 0),
                (48, 26, 1.02, 1.01, 0), (115, 55, 1.00, 1.00, 0),
                (195, 45, 1.08, 1.00, 0), (235, 40, 1.05, 1.00, 0),
            ],
            "roll_knee": 0.72,
            "post_high": (0.0, -0.008, -0.035),
        },
    },
    {
        "file": "solar_03_late_morning.cube",
        "id": "solar_03_late_morning",
        "title": "Solar 03 Late Morning - Solar Altitude +24 deg",
        "cn": "晨光向午",
        "grid_en": "LATE AM · +24°",
        "grid_note": "清亮通透 · 明净钴蓝",
        "subtitle": "LATE AM · +24° · 清亮通透 · 明净钴蓝",
        "vignette": 0.02,
        "grain": 0.005,
        "notes": "Late-morning clarity: clean bright whites, cobalt/cyan sky, light gold mids, "
                 "fresh natural vivid colour without the noon fist.",
        "math": {
            "exposure": 1.13, "wb": (0.985, 1.015, 1.03),
            "lift": (0.018, 0.022, 0.028), "gamma": (1.05, 1.06, 1.08), "gain": (0.988, 0.99, 1.0),
            "contrast": 3.3, "pivot": 0.45,
            "shadow": (-0.012, 0.014, 0.038), "mid": (0.014, 0.010, -0.004),
            "high": (0.030, 0.012, -0.016),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 1.08, "vibrance": 1.16,
            "bands": [
                (228, 42, 1.28, 1.05, 0), (192, 38, 1.20, 1.04, 0),
                (120, 55, 1.08, 1.02, 0), (50, 30, 1.00, 1.00, 0),
                (28, 32, 1.00, 1.00, 0), (5, 24, 1.00, 1.00, 0),
                (320, 28, 1.00, 1.00, 0),
            ],
            "roll_knee": 0.85,
            "post_high": (0.0, -0.004, -0.020),
        },
    },
    {
        "file": "solar_04_noon.cube",
        "id": "solar_04_noon",
        "title": "Solar 04 High Noon - Solar Altitude +62 deg",
        "cn": "正午烈阳",
        "grid_en": "HIGH NOON · +62°",
        "grid_note": "硬朗烈阳 · 翠绿钴蓝",
        "subtitle": "HIGH NOON · +62° · 硬朗烈阳 · 翠绿钴蓝",
        "vignette": 0.06,
        "grain": 0.008,
        "notes": "Direct sun power: hard S curve, deep crisp blacks, blazing clean whites, "
                 "vivid emerald greens and cobalt sky, slightly warm highlights.",
        "math": {
            "exposure": 1.045, "wb": (1.035, 1.00, 0.995),
            "lift": (0.002, 0.003, 0.005), "gamma": (1.05, 1.05, 1.07), "gain": (0.992, 0.996, 1.0),
            "contrast": 8.8, "pivot": 0.43,
            "shadow": (-0.006, 0.0, 0.012), "mid": (0.008, 0.004, -0.004),
            "high": (0.030, 0.012, -0.018),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 1.28, "vibrance": 1.28,
            "bands": [
                (122, 42, 1.42, 1.05, 12), (228, 38, 1.42, 1.03, -4),
                (190, 35, 1.30, 1.04, 0), (52, 28, 1.06, 1.01, 0),
                (28, 28, 1.02, 1.00, 0), (5, 22, 1.05, 1.00, 0),
                (330, 25, 1.04, 1.00, 0),
            ],
            "roll_knee": 0.86,
            "post_high": (0.0, -0.008, -0.030),
        },
    },
    {
        "file": "solar_05_golden.cube",
        "id": "solar_05_golden",
        "title": "Solar 05 Golden - Solar Altitude +14 deg",
        "cn": "斜阳渐落",
        "grid_en": "GOLDEN · +14°",
        "grid_note": "蜜金暖调 · 奶油滚降",
        "subtitle": "GOLDEN · +14° · 蜜金暖调 · 奶油滚降",
        "vignette": 0.08,
        "grain": 0.015,
        "notes": "Honey-amber and apricot gold, velvet copper-brown shadows, creamy rolled highlights "
                 "with a halation-like warm glow; lifted red-orange luminance.",
        "math": {
            "exposure": 1.075, "wb": (1.115, 1.005, 0.895),
            "lift": (0.048, 0.032, 0.020), "gamma": (1.09, 1.015, 0.90), "gain": (1.0, 0.965, 0.895),
            "contrast": 2.8, "pivot": 0.46,
            "shadow": (0.050, 0.012, -0.004), "mid": (0.050, 0.008, -0.034),
            "high": (0.068, 0.016, -0.040),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 1.11, "vibrance": 1.14,
            "bands": [
                (4, 24, 1.14, 1.08, 0), (30, 38, 1.26, 1.06, 0),
                (52, 28, 1.10, 1.03, 0), (110, 48, 0.88, 1.02, -14),
                (190, 35, 0.78, 1.00, 0), (235, 35, 0.76, 1.00, 0),
            ],
            "roll_knee": 0.60,
            "post_high": (0.0, -0.010, -0.048),
        },
    },
    {
        "file": "solar_06_horizon.cube",
        "id": "solar_06_horizon",
        "title": "Solar 06 Horizon - Solar Altitude 0 deg - HERO",
        "cn": "悬日地平线",
        "grid_en": "HORIZON · 0°",
        "grid_note": "熔金橙 × 暮紫 · 系列招牌",
        "subtitle": "HORIZON · 0° · 熔金橙 × 暮紫",
        "vignette": 0.11,
        "grain": 0.012,
        "notes": "HERO. The sun on the horizon: burning vermilion-orange highlights and bright mids, "
                 "deep violet/indigo shadows, sunk blacks, the strongest complementary split of the series.",
        "math": {
            "exposure": 1.03, "wb": (1.07, 0.985, 0.95),
            "lift": (0.010, 0.006, 0.025), "gamma": (1.08, 1.00, 1.02), "gain": (1.0, 0.95, 0.915),
            "contrast": 6.8, "pivot": 0.47,
            "shadow": (0.022, -0.024, 0.074), "mid": (0.022, -0.010, 0.032),
            "high": (0.080, 0.024, -0.036),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 1.24, "vibrance": 1.26,
            "bands": [
                (3, 25, 1.40, 1.06, 0), (25, 36, 1.40, 1.05, 0),
                (50, 30, 1.20, 1.03, -7), (110, 50, 0.72, 1.00, -16),
                (190, 30, 1.00, 1.00, 0), (228, 34, 1.24, 1.02, 10),
                (270, 30, 1.30, 1.02, 0), (325, 35, 1.28, 1.02, 0),
                (27, 16, 0.75, 0.96, 0),
            ],
            "roll_knee": 0.80,
            "post_high": (0.0, -0.020, -0.055),
        },
    },
    {
        "file": "solar_07_dusk.cube",
        "id": "solar_07_dusk",
        "title": "Solar 07 Dusk - Solar Altitude -6 deg",
        "cn": "暮色蓝调",
        "grid_en": "DUSK · -6°",
        "grid_note": "宝石钴蓝 · 洋红残光",
        "subtitle": "DUSK · -6° · 宝石钴蓝 · 洋红残光",
        "vignette": 0.11,
        "grain": 0.020,
        "notes": "Deep gem cobalt-blue shadows and mids with a last magenta/warm-gold rim highlight; "
                 "rich, dense blue-hour cinema. Darker and far more saturated than dawn.",
        "math": {
            "exposure": 0.94, "wb": (0.91, 0.95, 1.075),
            "lift": (0.012, 0.024, 0.055), "gamma": (0.94, 0.97, 1.04), "gain": (0.90, 0.92, 0.985),
            "contrast": 4.8, "pivot": 0.44,
            "shadow": (-0.016, 0.004, 0.072), "mid": (-0.020, 0.008, 0.072),
            "high": (0.072, 0.010, 0.022),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 1.18, "vibrance": 1.14,
            "bands": [
                (232, 45, 1.32, 1.04, 5), (200, 35, 1.20, 1.03, 0),
                (325, 35, 1.32, 1.03, 0), (275, 30, 1.28, 1.02, 0),
                (30, 30, 0.82, 1.00, 0), (55, 25, 0.80, 1.00, 0),
                (115, 50, 0.80, 1.00, 0), (5, 25, 1.05, 1.00, 0),
            ],
            "roll_knee": 0.78,
            "post_high": (0.0, -0.045, -0.025),
        },
    },
    {
        "file": "solar_08_moon.cube",
        "id": "solar_08_moon",
        "title": "Solar 08 Moon - Moon at Zenith",
        "cn": "皓月当空",
        "grid_en": "MOONLIGHT · 月上中天",
        "grid_note": "银蓝月色 · 冷银清辉",
        "subtitle": "MOONLIGHT · 月上中天 · 银蓝月色",
        "vignette": 0.10,
        "grain": 0.032,
        "notes": "Silver-blue moonlight: low-saturation silvery mids, cold silver crisp highlights, "
                 "ink-blue blacks, warm hues strongly desaturated while cyan/steel survive, clean grain.",
        "math": {
            "exposure": 0.98, "wb": (0.92, 0.98, 1.07),
            "lift": (0.014, 0.024, 0.045), "gamma": (0.97, 1.00, 1.045), "gain": (0.925, 0.94, 0.98),
            "contrast": 4.6, "pivot": 0.44,
            "shadow": (-0.012, 0.012, 0.050), "mid": (0.000, 0.012, 0.040),
            "high": (0.012, 0.020, 0.038),
            "shadow_range": (0.04, 0.52), "high_range": (0.52, 0.95),
            "sat": 0.58, "vibrance": 1.0,
            "bands": [
                (30, 35, 0.42, 1.00, 0), (55, 28, 0.45, 1.00, 0),
                (5, 25, 0.42, 1.00, 0), (330, 25, 0.58, 1.00, 0),
                (115, 55, 0.45, 1.00, 0), (190, 40, 1.50, 1.03, 0),
                (230, 45, 1.45, 1.02, 0), (275, 25, 0.82, 1.00, 0),
            ],
            "roll_knee": 0.80,
            "post_high": (-0.035, -0.012, 0.0),
        },
    },
]
LOOK_BY_ID = {look["id"]: look for look in LOOKS}


# --------------------------------------------------------------------------- helpers
def clamp(x):
    return np.clip(x, 0.0, 1.0)


def luma(rgb):
    return rgb @ LUMA


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def logistic_curve(x, k, pivot):
    """Endpoint-anchored smooth S-curve; slope at pivot grows with k."""
    lo = 1.0 / (1.0 + np.exp(k * pivot))
    hi = 1.0 / (1.0 + np.exp(-k * (1.0 - pivot)))
    return (1.0 / (1.0 + np.exp(-k * (x - pivot))) - lo) / (hi - lo)


def rgb_to_hsv(rgb):
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    mx = np.max(rgb, axis=-1)
    mn = np.min(rgb, axis=-1)
    d = mx - mn
    safe = np.maximum(d, 1e-12)
    rc = (mx - r) / safe
    gc = (mx - g) / safe
    bc = (mx - b) / safe
    h = np.where(mx == r, bc - gc, np.where(mx == g, 2.0 + rc - bc, 4.0 + gc - rc))
    h = (h / 6.0) % 1.0
    h = np.where(d > 1e-12, h, 0.0)
    s = np.where(mx > 1e-12, d / np.maximum(mx, 1e-12), 0.0)
    return np.stack([h, s, mx], axis=-1)


def hsv_to_rgb(hsv):
    h, s, v = hsv[..., 0], hsv[..., 1], hsv[..., 2]
    h6 = (h % 1.0) * 6.0
    i = np.floor(h6).astype(np.int32) % 6
    f = h6 - np.floor(h6)
    p = v * (1.0 - s)
    q = v * (1.0 - s * f)
    t = v * (1.0 - s * (1.0 - f))
    out = np.zeros(hsv.shape, dtype=np.float64)
    choices = ((v, t, p), (q, v, p), (p, v, t), (p, q, v), (t, p, v), (v, p, q))
    for k, (a, b_, c_) in enumerate(choices):
        m = i == k
        out[..., 0] = np.where(m, a, out[..., 0])
        out[..., 1] = np.where(m, b_, out[..., 1])
        out[..., 2] = np.where(m, c_, out[..., 2])
    return out


def apply_bands(hsv, bands):
    """Partition-of-unityish hue bands: raised-cosine weights, normalized when overlapping."""
    h, s, v = hsv[..., 0], hsv[..., 1], hsv[..., 2]
    wsum = np.zeros_like(h)
    dsat = np.zeros_like(h)
    dval = np.zeros_like(h)
    dhue = np.zeros_like(h)
    for centre, width, sat_mul, val_mul, hue_shift in bands:
        d = np.abs((h - centre / 360.0 + 0.5) % 1.0 - 0.5)
        w = 0.5 * (1.0 + np.cos(np.pi * np.clip(d / (width / 360.0), 0.0, 1.0)))
        wsum += w
        dsat += w * (sat_mul - 1.0)
        dval += w * (val_mul - 1.0)
        dhue += w * (hue_shift / 360.0)
    denom = np.maximum(1.0, wsum)
    out = np.stack([
        (h + dhue / denom) % 1.0,
        s * (1.0 + dsat / denom),
        v * (1.0 + dval / denom),
    ], axis=-1)
    return out


def highlight_rolloff(x, knee):
    """C1 cubic shoulder from (knee, knee) to (1, 1); derivative 1 at knee, 0 at white."""
    t = np.clip((x - knee) / (1.0 - knee), 0.0, 1.0)
    h = -t ** 3 + t ** 2 + t
    return np.where(x > knee, knee + (1.0 - knee) * h, x)


def grade(rgb, look):
    """Apply one solar look to an (..., 3) display-domain RGB array in [0, 1]."""
    m = look["math"]
    x = np.asarray(rgb, dtype=np.float64) * m.get("exposure", 1.0)
    x = x * np.asarray(m.get("wb", (1, 1, 1)), dtype=np.float64)

    lift = np.asarray(m.get("lift", (0, 0, 0)), dtype=np.float64)
    gamma = np.asarray(m.get("gamma", (1, 1, 1)), dtype=np.float64)
    gain = np.asarray(m.get("gain", (1, 1, 1)), dtype=np.float64)
    x = lift + (gain - lift) * np.power(np.clip(x, 0.0, 4.0), 1.0 / gamma)

    x = logistic_curve(x, m["contrast"], m["pivot"])

    l = luma(x)
    s0, s1 = m.get("shadow_range", (0.04, 0.52))
    h0, h1 = m.get("high_range", (0.52, 0.95))
    ws = 1.0 - smoothstep(s0, s1, l)
    wh = smoothstep(h0, h1, l)
    wm = np.clip(1.0 - ws - wh, 0.0, 1.0)
    x = x + (np.asarray(m.get("shadow", (0, 0, 0))) * ws[..., None]
             + np.asarray(m.get("mid", (0, 0, 0))) * wm[..., None]
             + np.asarray(m.get("high", (0, 0, 0))) * wh[..., None])
    x = np.clip(x, 0.0, 1.30)

    l = luma(x)
    x = l[..., None] + (x - l[..., None]) * m.get("sat", 1.0)

    mx = np.max(x, axis=-1)
    mn = np.min(x, axis=-1)
    chroma = mx - mn
    sat_now = np.clip(chroma / np.maximum(mx, 1e-9), 0.0, 1.0)
    vib = m.get("vibrance", 1.0)
    vf = 1.0 + (vib - 1.0) * (1.0 - sat_now) ** 1.3
    x = l[..., None] + (x - l[..., None]) * vf[..., None]
    x = np.clip(x, 0.0, 1.30)

    hsv = rgb_to_hsv(x)
    hsv = apply_bands(hsv, m.get("bands", []))
    x = hsv_to_rgb(hsv)

    x = highlight_rolloff(x, m.get("roll_knee", 0.80))
    post_high = m.get("post_high")
    if post_high is not None:
        # Bias the already-rolled highlights (white bias): keeps a soft rose-gold / amber /
        # magenta / silver signature visible even where every channel would otherwise clip.
        x = x + np.asarray(post_high, dtype=np.float64) * wh[..., None]
    x = x + np.asarray(m.get("final_lift", (0, 0, 0)), dtype=np.float64)
    return clamp(x)


# --------------------------------------------------------------------------- cube I/O
def make_grid(size=SIZE):
    """(N^3, 3) lattice in the standard .cube row order: R fastest, G middle, B slowest."""
    idx = np.arange(size ** 3)
    r = idx % size
    g = (idx // size) % size
    b = idx // (size * size)
    vals = np.linspace(0.0, 1.0, size)
    return np.stack([vals[r], vals[g], vals[b]], axis=-1)


# The .cube headers below keep the creation-time label "调色研发/gen_solar_luts.py";
# this file is the same generator, distributed in the repository under tools/.
HEADER_LINES = [
    "# Marktime original procedural 3D LUT - Solar Altitude Series - MIT / CC0",
    "# Project: Marktime (com.marktime), an MIT open-source filter and watermark camera.",
    "# Generator: 调色研发/gen_solar_luts.py - numpy; deterministic, original analytic math.",
    "# No third-party LUT data, photographs, or sampled colour-grading assets were used.",
    "# License: LUT data CC0 1.0 Universal / MIT; generator script MIT.",
    "# Adobe .cube: LUT_3D_SIZE 33; DOMAIN_MIN 0 0 0; DOMAIN_MAX 1 1 1.",
    "# ORDER: BLUE outer loop, GREEN middle loop, RED inner loop (RED changes fastest).",
    "# Rows are display-referred RGB in [0,1], six decimals; 33^3 = 35937 data rows.",
    "# Index formula: R = i % 33, G = (i // 33) % 33, B = i // 1089.",
    "# Pipeline: exposure/WB -> per-channel lift/gamma/gain -> logistic tone curve ->",
    "#   luma-masked split tone -> Rec.709 saturation+vibrance -> HSV hue-band",
    "#   selective sat/value/hue -> C1 cubic highlight shoulder -> clamp [0,1].",
]


def cube_text(look, rows):
    head = list(HEADER_LINES)
    head += [
        f"# Look: {look['id']} - {look['cn']} - {look['grid_en']}",
        f"# {look['notes']}",
        f"# LUT-only look; preset adds only vignette={look['vignette']} and grain={look['grain']} "
        "through LutMath.applyGrade (contrast/saturation/exposure/temperature stay neutral).",
        f'TITLE "{look["title"]}"',
        "LUT_3D_SIZE 33",
        "DOMAIN_MIN 0.0 0.0 0.0",
        "DOMAIN_MAX 1.0 1.0 1.0",
    ]
    body = "\n".join(f"{row[0]:.6f} {row[1]:.6f} {row[2]:.6f}" for row in rows)
    return "\n".join(head) + "\n" + body + "\n"


def write_manifest():
    path = LUT_DIR / "luts_manifest.txt"
    prior = [line.strip() for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]
    base = [name for name in prior if not name.startswith("solar_")]
    solar = [look["file"] for look in LOOKS]
    if "original.cube" in base:
        k = base.index("original.cube") + 1
        merged = base[:k] + solar + base[k:]
    else:
        merged = solar + base
    path.write_text("\n".join(merged) + "\n", encoding="utf-8", newline="\n")
    return merged


def main():
    LUT_DIR.mkdir(parents=True, exist_ok=True)
    grid = make_grid()
    for look in LOOKS:
        rows = grade(grid, look)
        assert rows.shape == (SIZE ** 3, 3)
        assert np.isfinite(rows).all() and rows.min() >= 0.0 and rows.max() <= 1.0
        path = LUT_DIR / look["file"]
        path.write_text(cube_text(look, rows), encoding="utf-8", newline="\n")
        black = rows.reshape(SIZE, SIZE, SIZE, 3)[0, 0, 0]
        white = rows.reshape(SIZE, SIZE, SIZE, 3)[-1, -1, -1]
        print(f"{look['file']}: {path.stat().st_size} bytes, rows={rows.shape[0]}, "
              f"range=[{rows.min():.4f},{rows.max():.4f}], "
              f"black=({black[0]:.3f},{black[1]:.3f},{black[2]:.3f}), "
              f"white=({white[0]:.3f},{white[1]:.3f},{white[2]:.3f})")
    manifest = write_manifest()
    print("manifest:", ", ".join(manifest))
    return 0


if __name__ == "__main__":
    sys.exit(main())
