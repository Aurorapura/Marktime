#!/usr/bin/env python3
"""Marktime original procedural 3D LUT generator (MIT / CC0).

Pure Python standard library, deterministic. No third-party LUT data or
photographs are used: every look is computed from the formulas below.
Output is an Adobe .cube 3D LUT with R changing fastest (inner loop),
G middle, B slowest (outer loop). Cube size N=33, N**3 = 35937 rows.
"""

from __future__ import annotations

import colorsys
import math
from pathlib import Path

SIZE = 33
PROJECT_DIR = Path(__file__).resolve().parent.parent
OUT_DIR = PROJECT_DIR / "app" / "src" / "main" / "assets" / "luts"


# --------------------------------------------------------------------------- maths

def clamp(value: float) -> float:
    if value < 0.0:
        return 0.0
    if value > 1.0:
        return 1.0
    return value


def mix(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def smoothstep(edge0: float, edge1: float, x: float) -> float:
    if edge0 == edge1:
        return 0.0 if x < edge0 else 1.0
    t = clamp((x - edge0) / (edge1 - edge0))
    return t * t * (3.0 - 2.0 * t)


def luma(rgb) -> float:
    return 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]


def contrast_curve(v: float, contrast: float) -> float:
    """Smooth, endpoint-anchored S curve. contrast>1 stronger, <1 softer."""
    v = clamp(v)
    if contrast == 1.0 or v == 0.0 or v == 1.0:
        return v
    t = 2.0 * v - 1.0
    a = abs(t)
    if a < 1e-12:
        return 0.5
    shaped = 0.5 * (a ** (1.0 / contrast))
    return clamp(0.5 + shaped if t > 0.0 else 0.5 - shaped)


def tone_channel(v: float, lift: float, gain: float, gamma: float, contrast: float) -> float:
    v = clamp(v)
    if gamma != 1.0:
        v = v ** gamma
    if contrast != 1.0:
        v = contrast_curve(v, contrast)
    return clamp(lift + (gain - lift) * v)


def tone_rgb(rgb, lift=(0.0, 0.0, 0.0), gain=(1.0, 1.0, 1.0),
             gamma=(1.0, 1.0, 1.0), contrast=1.0):
    return tuple(
        tone_channel(rgb[i], lift[i], gain[i], gamma[i], contrast) for i in range(3)
    )


def saturate(rgb, amount: float):
    """Luma-preserving chroma mix (alpha=0 grey, 1 unchanged, >1 richer)."""
    y = luma(rgb)
    return tuple(clamp(y + (c - y) * amount) for c in rgb)


def split_tone(rgb, shadows=(0.0, 0.0, 0.0), highlights=(0.0, 0.0, 0.0),
               strength=1.0, power=2.0):
    """Additive, luma-weighted shadow and highlight tints."""
    y = luma(rgb)
    shadow_w = (1.0 - y) ** power
    highlight_w = y ** power
    out = []
    for i in range(3):
        value = rgb[i] + strength * (shadow_w * shadows[i] + highlight_w * highlights[i])
        out.append(clamp(value))
    return tuple(out)


def hue_band_weight(h: float, center: float, width: float) -> float:
    d = abs(h - center)
    d = min(d, 1.0 - d)
    if d >= width:
        return 0.0
    inner = width * 0.30
    if d <= inner:
        return 1.0
    t = (d - inner) / (width - inner)
    return 1.0 - t * t * (3.0 - 2.0 * t)


def selective_hsv(rgb, bands):
    """HSV selective colour with smooth hue bands.

    bands: iterable of (center, width, hue_shift, sat_mul, val_mul), with hue
    in 0..1 and width the half-band in hue units. A saturation gate avoids
    touching near-neutrals where hue is unstable.
    """
    h, s, v = colorsys.rgb_to_hsv(*rgb)
    gate = smoothstep(0.02, 0.10, s)
    if gate <= 0.0:
        return rgb
    for center, width, shift, sat_mul, val_mul in bands:
        w = hue_band_weight(h, center, width) * gate
        if w <= 0.0:
            continue
        h = (h + shift * w) % 1.0
        s = clamp(s * (1.0 + (sat_mul - 1.0) * w))
        v = clamp(v * (1.0 + (val_mul - 1.0) * w))
    return colorsys.hsv_to_rgb(h, s, v)


def neutralize_tinted_paper(rgb, strength=0.46, highlight_boost=0.22):
    """Pull near-neutral, low-saturation pixels toward neutral (document paper)."""
    h, s, v = colorsys.rgb_to_hsv(*rgb)
    low = 1.0 - smoothstep(0.08, 0.42, s)
    if low <= 0.0:
        return rgb
    amount = strength + highlight_boost * smoothstep(0.55, 0.95, v)
    s = clamp(s * (1.0 - clamp(amount) * low))
    return colorsys.hsv_to_rgb(h, s, v)


# --------------------------------------------------------------------------- looks

def grade_original(rgb):
    # Reference identity LUT. The original preset deliberately uses lutAssetPath=null.
    return (rgb[0], rgb[1], rgb[2])


def grade_cream_warm(rgb):
    c = tone_rgb(
        rgb,
        lift=(0.032, 0.030, 0.031),
        gain=(0.985, 0.978, 0.940),
        gamma=(0.985, 0.990, 1.000),
        contrast=0.94,
    )
    c = selective_hsv(c, [
        (0.055, 0.085, 0.006, 0.93, 1.015),   # orange toward peach
        (0.290, 0.110, -0.028, 0.78, 0.985),  # yellow-green toward soft olive
        (0.550, 0.130, 0.015, 0.86, 1.000),   # airy cyan-blue
    ])
    c = split_tone(
        c,
        shadows=(0.010, 0.004, -0.002),
        highlights=(0.012, 0.006, -0.008),
        strength=1.0, power=1.8,
    )
    return tuple(clamp(v) for v in c)


def grade_film_olympus(rgb):
    c = tone_rgb(
        rgb,
        lift=(0.012, 0.014, 0.016),
        gain=(0.978, 0.982, 0.985),
        gamma=(0.995, 0.985, 0.975),
        contrast=0.97,
    )
    c = split_tone(
        c,
        shadows=(-0.006, 0.018, 0.030),
        highlights=(-0.004, 0.008, 0.012),
        strength=1.0, power=1.8,
    )
    c = selective_hsv(c, [
        (0.055, 0.080, 0.006, 0.94, 1.025),   # clean pale skin
        (0.270, 0.120, 0.030, 0.84, 0.990),   # yellow-green into cool film foliage
        (0.560, 0.140, 0.000, 0.92, 1.000),   # restrained blue
    ])
    c = saturate(c, 0.96)
    return tuple(clamp(v) for v in c)


def grade_forest_mist(rgb):
    c = tone_rgb(
        rgb,
        lift=(0.013, 0.018, 0.016),
        gain=(0.972, 0.965, 0.925),
        gamma=(1.020, 1.030, 1.030),
        contrast=0.96,
    )
    c = selective_hsv(c, [
        (0.050, 0.070, 0.000, 0.90, 1.030),   # keep warm skin alive
        (0.160, 0.060, 0.055, 0.68, 0.980),   # yellow -> soft green-olive
        (0.300, 0.120, 0.035, 0.62, 0.940),   # ink-green leaning cyan
        (0.500, 0.080, 0.000, 0.85, 1.000),   # calm cyan
    ])
    c = saturate(c, 0.92)
    c = split_tone(
        c,
        shadows=(-0.005, 0.018, 0.012),
        highlights=(0.022, 0.014, -0.030),
        strength=1.0, power=1.8,
    )
    return tuple(clamp(v) for v in c)


def grade_neon_dusk(rgb):
    c = tone_rgb(
        rgb,
        lift=(0.008, 0.011, 0.018),
        gain=(0.950, 0.950, 0.950),
        gamma=(1.020, 1.008, 0.995),
        contrast=1.08,
    )
    c = selective_hsv(c, [
        (0.055, 0.075, 0.006, 1.02, 1.030),   # warm, vivid skin
        (0.550, 0.140, 0.012, 1.16, 1.000),   # electric cyan-blue
        (0.850, 0.100, 0.000, 1.12, 1.000),   # saturated magenta
    ])
    c = split_tone(
        c,
        shadows=(-0.006, 0.050, 0.080),
        highlights=(0.055, 0.015, 0.020),
        strength=1.0, power=2.0,
    )
    return tuple(clamp(v) for v in c)


def grade_doc_crisp(rgb):
    c = tone_rgb(
        rgb,
        lift=(0.002, 0.002, 0.002),
        gain=(1.000, 1.000, 1.000),
        gamma=(0.940, 0.940, 0.940),
        contrast=1.06,
    )
    c = neutralize_tinted_paper(c, strength=0.46, highlight_boost=0.22)
    c = selective_hsv(c, [
        (0.140, 0.065, 0.000, 0.76, 1.000),   # reduce yellow cast
        (0.620, 0.075, 0.000, 0.86, 1.000),   # reduce blue cast
    ])
    c = saturate(c, 0.97)
    return tuple(clamp(v) for v in c)


def grade_clarity_mono(rgb):
    # Panchromatic silver-gelatin luminance mix (R slightly high, blue low).
    l = 0.30 * rgb[0] + 0.60 * rgb[1] + 0.10 * rgb[2]
    l = tone_channel(l, lift=0.014, gain=0.976, gamma=0.990, contrast=1.10)
    hi = smoothstep(0.12, 0.92, l)
    lo = 1.0 - hi
    return (
        clamp(l + 0.020 * hi - 0.003 * lo),
        clamp(l + 0.007 * hi),
        clamp(l - 0.040 * hi + 0.006 * lo),
    )


def grade_slate_pro(rgb):
    c = tone_rgb(
        rgb,
        lift=(0.006, 0.010, 0.018),
        gain=(0.972, 0.982, 0.990),
        gamma=(0.995, 0.990, 1.000),
        contrast=1.04,
    )
    c = split_tone(
        c,
        shadows=(-0.006, 0.001, 0.015),
        highlights=(-0.010, 0.001, 0.012),
        strength=0.9, power=1.8,
    )
    c = saturate(c, 0.95)
    c = selective_hsv(c, [
        (0.055, 0.080, 0.004, 1.18, 1.030),   # protect red-orange skin
        (0.300, 0.110, 0.020, 0.86, 1.000),   # cool restrained green
        (0.560, 0.120, 0.000, 1.04, 1.000),   # keep slate blue
    ])
    return tuple(clamp(v) for v in c)


LUT_SPECS = [
    {
        "id": "original",
        "title": "Marktime Original (identity)",
        "look": "Original: neutral identity LUT; matching FilterPreset lutAssetPath is null.",
        "grade": grade_original,
        "notes": [
            "Identity transfer: output RGB equals input RGB for every point of the 33^3 cube.",
            "R=G=B planes stay neutral; primaries and all intermediate colours pass through unchanged.",
            "Kept as a reference LUT for QA and optional neutral pipeline tests.",
            "BuiltinFilters.kt sets original.lutAssetPath = null, lutIntensity = 1.0.",
            "The original preset contributes only its small contrast/saturation/temperature fields.",
            "We still ship this file so all eight filter IDs have a matching .cube asset.",
            "Using this file with any positive intensity must be colour-neutral by design.",
        ],
    },
    {
        "id": "cream_warm",
        "title": "Marktime Cream Warm",
        "look": "Cream warm sun: milky soft contrast, peachy skin, quiet olive greens.",
        "grade": grade_cream_warm,
        "notes": [
            "grade_cream_warm: warm cream sun with low-contrast soft tones and lifted shadows.",
            "Base curves: contrast 0.94; lift 0.032/0.030/0.031; gain 0.985/0.978/0.940.",
            "Gamma is 0.985/0.990/1.000, keeping skin mids clear while blue highlights become cream.",
            "Selective orange band center 0.055: +0.006 hue, sat x0.93, value x1.015 (peachy skin).",
            "Selective yellow-green band center 0.290: -0.028 hue, sat x0.78 (soft olive greens).",
            "Selective cyan-blue band center 0.550: +0.015 hue, sat x0.86 (airy atmosphere).",
            "Split-tone: shadows (+0.010,+0.004,-0.002), highlights (+0.012,+0.006,-0.008), power 1.8.",
            "Matching preset: lutIntensity 0.85, contrast 0.97, saturation 0.98 (applied separately).",
        ],
    },
    {
        "id": "film_olympus",
        "title": "Marktime Film Olympus",
        "look": "Clean cool-white daylight film with blue-green shadows and restrained colour.",
        "grade": grade_film_olympus,
        "notes": [
            "grade_film_olympus: clean cool-white daylight film with restrained colour.",
            "Base: contrast 0.97; lift 0.012/0.014/0.016; gain 0.978/0.982/0.985.",
            "Gamma 0.995/0.985/0.975 cools midtones while keeping whites clean and softly lifted.",
            "Split-tone shadows (-0.006,+0.018,+0.030) create blue-green film shadows.",
            "Split-tone highlights (-0.004,+0.008,+0.012) give a slight cyan-blue white point.",
            "Selective orange 0.055: +0.006 hue, sat x0.94, value x1.025 (clean pale skin).",
            "Selective green-yellow 0.270: +0.030 hue, sat x0.84 (airy cool foliage).",
            "Final luma saturation mix 0.96; preset intensity 0.78, saturation 0.92, grain 0.025.",
        ],
    },
    {
        "id": "forest_mist",
        "title": "Marktime Forest Mist",
        "look": "Low-saturation ink-green forest with deep soft shadows and cream highlights.",
        "grade": grade_forest_mist,
        "notes": [
            "grade_forest_mist: low-saturation ink-green forest with deep soft shadows.",
            "Base: contrast 0.96; lift 0.013/0.018/0.016; gain 0.972/0.965/0.925; gamma 1.02/1.03/1.03.",
            "The warmer gain lends a creamy highlight while lifted cool-green shadows stay soft.",
            "Selective skin/orange 0.050: sat x0.90, value x1.030 (keeps people from going grey).",
            "Selective yellow 0.160: +0.055 hue, sat x0.68 (turns yellows into quiet olive-green).",
            "Selective green 0.300: +0.035 hue, sat x0.62, value x0.94 (ink-green, leaning cyan).",
            "Cyan 0.500 is lightly muted at x0.85; final luma saturation mix is 0.92.",
            "Split-tone adds shadows (-0.005,+0.018,+0.012), highlights (+0.022,+0.014,-0.030).",
        ],
    },
    {
        "id": "neon_dusk",
        "title": "Marktime Neon Dusk",
        "look": "Cyan-blue night shadows and warm rose-magenta dusk highlights.",
        "grade": grade_neon_dusk,
        "notes": [
            "grade_neon_dusk: cyan-blue shadows and magenta / warm-rose highlights.",
            "Base: contrast 1.08; gamma 1.020/1.008/0.995; lift 0.008/0.011/0.018; neutral gain 0.950.",
            "Selective skin/orange 0.055: +0.006 hue, sat x1.02, value x1.030 (warm vivid skin).",
            "Selective cyan-blue 0.550: +0.012 hue, sat x1.16; magenta 0.850 is pushed to sat x1.12.",
            "Split-tone shadows (-0.006,+0.050,+0.080) wash the low end in electric cyan-blue.",
            "Split-tone highlights (+0.055,+0.015,+0.020) lift the top end toward warm rose-magenta.",
            "Luma weights use power 2.0 so the contrast between cool shadows and warm highs is clear.",
            "Preset intensity 0.85, contrast 1.08, saturation 1.12, vignette 0.12 are applied separately.",
        ],
    },
    {
        "id": "doc_crisp",
        "title": "Marktime Doc Crisp",
        "look": "Neutral, bright document whites with crisp dark text and restrained colour.",
        "grade": grade_doc_crisp,
        "notes": [
            "grade_doc_crisp: neutral daylight document look with bright clean whites and crisp ink.",
            "Base: gamma 0.94, contrast 1.06, lift 0.002, gain 1.0 for a gentle high-key lift.",
            "Paper-cast removal: neutralise low-saturation pixels (strength 0.46, highlight boost 0.22).",
            "Selective yellow 0.140 is muted to x0.76 and blue 0.620 to x0.86 to cancel light casts.",
            "Final luma saturation mix x0.97; strongly coloured text/highlighters remain readable.",
            "Anchors: pure white paper stays at 1.0 and pure black ink stays near 0.002.",
            "Preset intensity 0.60 supplies further exposure +0.08, contrast 1.15, saturation 0.96.",
        ],
    },
    {
        "id": "clarity_mono",
        "title": "Marktime Clarity Monochrome",
        "look": "Silver-gelatin monochrome with warm-silver toning and a strong midtone slope.",
        "grade": grade_clarity_mono,
        "notes": [
            "grade_clarity_mono: silver-gelatin monochrome with a subtle warm-silver tone.",
            "Panchromatic luminance mix: 0.30 R + 0.60 G + 0.10 B, slightly dramatic on blue skies.",
            "Tone: gamma 0.99, contrast 1.10, lift 0.014, gain 0.976; steep midtones add local punch.",
            "Toning is non-grey: highlights gain R +0.020, G +0.007, B -0.040 relative to neutral.",
            "Shadows get a faint cool lift (R -0.003, G 0.0, B +0.006), like warm silver print tones.",
            "Black output is about (0.011, 0.014, 0.020); white is warm cream rather than dead white.",
            "Matching preset: lutIntensity 0.90, contrast 1.20, vignette 0.08, grain 0.015, saturation 1.0.",
        ],
    },
    {
        "id": "slate_pro",
        "title": "Marktime Slate Pro",
        "look": "Cool slate-blue neutral with protected lively warm skin for engineering records.",
        "grade": grade_slate_pro,
        "notes": [
            "grade_slate_pro: cool slate-blue neutral with protected warm skin for work records.",
            "Base: contrast 1.04; lift 0.006/0.010/0.018; gain 0.972/0.982/0.990; gamma 0.995/0.990/1.000.",
            "Split-tone adds cool shadows (-0.006,+0.001,+0.015) and cool highs (-0.010,+0.001,+0.012).",
            "Global luma saturation mix 0.95; selective red-orange 0.055 boosts sat x1.18 and value x1.03.",
            "Orange-red protection keeps skin lively instead of grey; hue is nudged +0.004 toward peach.",
            "Green 0.300 is shifted +0.020 and muted x0.86; slate blue 0.560 is kept at x1.04 saturation.",
            "Preset intensity 0.78, contrast 1.06, saturation 0.88, temperature -0.05 are applied separately.",
        ],
    },
]


# --------------------------------------------------------------------------- .cube writing

COMMON_HEADER = [
    "# Marktime original procedural 3D LUT - MIT / CC0",
    "# Project: Marktime (com.marktime), an MIT open-source filter and watermark camera.",
    "# Generator: tools/generate_luts.py - Python standard library only; original math.",
    "# No third-party LUT data, photographs, or sampled colour-grading assets were used.",
    "# License: LUT data is released under CC0 1.0 / MIT. The generator script is MIT.",
    "# Adobe .cube: LUT_3D_SIZE 33; DOMAIN_MIN 0 0 0; DOMAIN_MAX 1 1 1.",
    "# ORDER: BLUE outer loop, GREEN middle loop, RED inner loop (RED changes fastest).",
    "# Rows are display-referred RGB in [0,1], six decimals; 33*33*33 = 35937 data rows.",
    "# Index formula: R = i % 33, G = (i // 33) % 33, B = i // 1089.",
    "# Tone: smooth anchored contrast + per-channel lift/gamma/gain.",
    "# Split-tone: luma-weighted shadow and highlight tints; saturation: luma mixes.",
    "# Selective colour: smooth HSV hue bands, saturation and value multipliers.",
    "# Output is clamped to [0,1] only at gamut borders; no random noise is used.",
    "# HSV hues in generator constants are normalized 0..1; skin is sampled near 0.055.",
    "# Comment lines are informational; standard .cube parsers ignore them.",
]
FOOTER = [
    "# Matching FilterPreset slider values (LUT intensity, contrast, saturation,",
    "# temperature, exposure, vignette, grain) live in core/filter/BuiltinFilters.kt.",
    "# Regenerate from the app parent directory with: python tools/generate_luts.py",
    "# Deterministic original build; do not edit numeric rows by hand.",
]
PAD_LINES = [
    "# Look notes: luma = 0.2126 R + 0.7152 G + 0.0722 B (display-referred domain).",
    "# Look notes: saturation mixes toward luma, which keeps skin and foliage hue stable.",
    "# Look notes: split-tone weights are (1 - luma)^power for shadows and luma^power for highlights.",
    "# Look notes: hue bands use a flat core and smooth 70% edge falloff, so there are no hue seams.",
    "# Look notes: all constants were chosen analytically for a 33^3 grid; no photo assets are used.",
    "# Look notes: the matching preset supplies exposure, contrast, saturation, temperature, vignette, grain.",
    "# Look notes: LUT intensity is blended with the identity by the render engine at runtime.",
    "# Look notes: colour values stay in display-referred 0..1; no linear-light conversion is baked.",
    "# Look notes: keep generated .cube files in app/src/main/assets/luts/ and list them in luts_manifest.txt.",
    "# Look notes: this LUT is a colour transform only; logo and text watermarks are separate layers.",
]


def header_comments(spec):
    lines = list(COMMON_HEADER)
    lines.append("# Look: " + spec["look"])
    lines.extend("# " + note for note in spec["notes"])
    lines.extend(FOOTER)
    if len(lines) > 35:
        raise ValueError(f"too many header lines for {spec['id']}: {len(lines)}")
    pad = 0
    while len(lines) < 35:
        lines.append(PAD_LINES[pad % len(PAD_LINES)])
        pad += 1
    return lines


def section_values():
    """R fastest, G middle, B slowest. Each coordinate is k/(SIZE-1)."""
    values = []
    for b in range(SIZE):
        for g in range(SIZE):
            for r in range(SIZE):
                values.append((r / (SIZE - 1), g / (SIZE - 1), b / (SIZE - 1)))
    return values


def generate_cube(spec, grid):
    header = header_comments(spec)
    lines = header + [
        f'TITLE "{spec["title"]}"',
        f"LUT_3D_SIZE {SIZE}",
        "DOMAIN_MIN 0.0 0.0 0.0",
        "DOMAIN_MAX 1.0 1.0 1.0",
    ]
    grade = spec["grade"]
    for rgb_in in grid:
        rgb_out = grade(rgb_in)
        for v in rgb_out:
            if not (0.0 <= v <= 1.0 and math.isfinite(v)):
                raise ValueError(f"{spec['id']} produced invalid {rgb_out!r} for {rgb_in!r}")
        lines.append(f"{rgb_out[0]:.6f} {rgb_out[1]:.6f} {rgb_out[2]:.6f}")
    return "\n".join(lines) + "\n"


def verify_cube(path, spec_id):
    header_count = 0
    data = []
    declared_size = None
    title = None
    with path.open("r", encoding="utf-8") as handle:
        for raw in handle:
            line = raw.strip()
            if not line:
                continue
            if line.startswith("#"):
                header_count += 1
                continue
            if line.startswith("TITLE "):
                title = line
                continue
            if line.startswith("LUT_3D_SIZE "):
                declared_size = int(line.split()[1])
                continue
            if line.startswith("DOMAIN_MIN ") or line.startswith("DOMAIN_MAX "):
                continue
            parts = line.split()
            if len(parts) != 3:
                raise ValueError(f"bad data line in {path}: {line!r}")
            data.append(tuple(float(v) for v in parts))
    if declared_size != SIZE:
        raise ValueError(f"{path}: size {declared_size} != {SIZE}")
    if len(data) != SIZE ** 3:
        raise ValueError(f"{path}: row count {len(data)} != {SIZE ** 3}")
    for triple in data:
        if not all(0.0 <= v <= 1.0 and math.isfinite(v) for v in triple):
            raise ValueError(f"{path}: out-of-range value {triple}")
    if len({v for triple in data for v in triple}) < 8:
        raise ValueError(f"{path}: suspiciously flat data")
    if header_count < 35:
        raise ValueError(f"{path}: expected at least 35 comment lines, got {header_count}")
    mins = tuple(min(t[i] for t in data) for i in range(3))
    maxs = tuple(max(t[i] for t in data) for i in range(3))
    lows = sum(1 for t in data for v in t if v <= 0.0)
    highs = sum(1 for t in data for v in t if v >= 1.0)
    return {
        "title": title, "rows": len(data), "header_comments": header_count,
        "mins": mins, "maxs": maxs, "low_channels": lows, "high_channels": highs,
    }


PATCHES = [
    ("black", (0.0, 0.0, 0.0)),
    ("white", (1.0, 1.0, 1.0)),
    ("gray50", (0.5, 0.5, 0.5)),
    ("skin", (0.80, 0.60, 0.48)),
    ("foliage", (0.20, 0.50, 0.20)),
    ("sky", (0.25, 0.45, 0.80)),
    ("paper", (0.97, 0.95, 0.90)),
    ("warm_hi", (1.0, 0.90, 0.70)),
]


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    grid = section_values()
    if len(grid) != SIZE ** 3:
        raise AssertionError("grid size mismatch")
    # Explicit selftest of row order: B outer, G middle, R fastest.
    if grid[:3] != [(0.0, 0.0, 0.0), (1.0 / 32.0, 0.0, 0.0), (2.0 / 32.0, 0.0, 0.0)]:
        raise AssertionError("R-fastest ordering failed")
    if grid[33] != (0.0, 1.0 / 32.0, 0.0) or grid[1089] != (0.0, 0.0, 1.0 / 32.0):
        raise AssertionError("G/B ordering failed")

    manifest = []
    for spec in LUT_SPECS:
        filename = spec["id"] + ".cube"
        manifest.append(filename)
        out_path = OUT_DIR / filename
        out_path.write_text(generate_cube(spec, grid), encoding="utf-8", newline="\n")
        stats = verify_cube(out_path, spec["id"])
        print(
            f'{filename:18s} {out_path.stat().st_size:6d} bytes  rows={stats["rows"]}  '
            f'header_comments={stats["header_comments"]}  '
            f'min=({stats["mins"][0]:.3f},{stats["mins"][1]:.3f},{stats["mins"][2]:.3f})  '
            f'max=({stats["maxs"][0]:.3f},{stats["maxs"][1]:.3f},{stats["maxs"][2]:.3f})  '
            f'clip0={stats["low_channels"]} clip1={stats["high_channels"]}'
        )

    (OUT_DIR / "luts_manifest.txt").write_text("\n".join(manifest) + "\n", encoding="utf-8", newline="\n")

    print("\nPATCH DIAGNOSTICS (sRGB 0..1):")
    for spec in LUT_SPECS:
        grade = spec["grade"]
        parts = []
        for name, rgb in PATCHES:
            out = grade(rgb)
            parts.append(f"{name}=({out[0]:.3f},{out[1]:.3f},{out[2]:.3f})")
        print(spec["id"] + ": " + " ".join(parts))

    print(f"\nVerified {len(LUT_SPECS)} LUT files, {SIZE}^3={SIZE ** 3} data rows each, in {OUT_DIR}")


if __name__ == "__main__":
    main()