import math
import os
import re
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_DIR = os.path.join(ROOT, "presentation", "canva_code_cards")
ASSETS_DIR = os.path.join(ROOT, "presentation", "assets")
FONTS_DIR = os.path.join(ROOT, "presentation", "fonts")
os.makedirs(OUT_DIR, exist_ok=True)

CONSOLA_REG = r"C:\Windows\Fonts\consola.ttf"
CONSOLA_BOLD = r"C:\Windows\Fonts\consolab.ttf"
POPPINS_BOLD = os.path.join(FONTS_DIR, "Poppins-Bold.ttf")
POPPINS_SEMI = os.path.join(FONTS_DIR, "Poppins-SemiBold.ttf")
POPPINS_MED = os.path.join(FONTS_DIR, "Poppins-Medium.ttf")

# Java 11 syntax colors (high contrast on #111622 obsidian slate)
COL_BG = (17, 22, 34, 255)
COL_CHROME = (25, 32, 49, 255)
COL_FOOTER = (21, 28, 43, 255)
COL_BORDER = (52, 66, 94, 255)
COL_GUTTER = (88, 106, 138, 255)
COL_TEXT = (241, 245, 249, 255)
COL_KEYWORD = (255, 130, 76, 255)     # SANTAP warm coral-orange
COL_TYPE = (96, 205, 255, 255)        # Sky blue
COL_METHOD = (255, 214, 102, 255)     # Warm amber
COL_NUMBER = (126, 232, 138, 255)     # Fresh mint green
COL_STRING = (165, 243, 192, 255)     # Soft green
COL_COMMENT = (128, 146, 174, 255)    # Slate muted
COL_CONST = (196, 165, 255, 255)      # Lavender constant

# Callout colors matching (1) Orange, (2) Emerald, (3) Sky Blue
CALLOUT_COLORS = {
    1: ((252, 100, 3), (252, 100, 3, 28)),     # SANTAP Orange
    2: ((16, 185, 129), (16, 185, 129, 26)),   # Emerald Green
    3: ((56, 189, 248), (56, 189, 248, 26)),   # Sky Blue
}

JAVA_KEYWORDS = {
    "public", "private", "protected", "static", "final", "void", "boolean",
    "float", "int", "long", "double", "if", "else", "return", "new", "this",
    "super", "null", "true", "false", "override"
}
JAVA_TYPES = {
    "LocationRequest", "Priority", "SantapRepository", "SensorEvent", "Sensor",
    "AppCompatDelegate", "SensorManager", "Math", "Context", "Location", "String",
    "Looper"
}

TOKEN_RE = re.compile(
    r'(//.*$)|("(?:[^"\\]|\\.)*")|(@[A-Za-z_]\w*)|(\b\d+(?:_\d+)*(?:\.\d+)?[fFLdD]?\b)|(\b[A-Z][A-Z0-9_]{2,}\b)|(\b[A-Za-z_]\w*\b)|([^\s\w])|(\s+)'
)


def tokenize_java(line):
    tokens = []
    matches = list(TOKEN_RE.finditer(line))
    for i, m in enumerate(matches):
        text = m.group(0)
        if m.group(1):
            col = COL_COMMENT
            bold = False
        elif m.group(2):
            col = COL_STRING
            bold = False
        elif m.group(3):
            col = COL_METHOD
            bold = True
        elif m.group(4):
            col = COL_NUMBER
            bold = True
        elif m.group(5):
            col = COL_CONST
            bold = True
        elif m.group(6):
            if text in JAVA_KEYWORDS:
                col = COL_KEYWORD
                bold = True
            elif text in JAVA_TYPES:
                col = COL_TYPE
                bold = True
            else:
                # Check if followed by '(' -> method name
                next_non_ws = ""
                for j in range(i + 1, len(matches)):
                    if not matches[j].group(8):
                        next_non_ws = matches[j].group(0)
                        break
                if next_non_ws == "(":
                    col = COL_METHOD
                    bold = False
                else:
                    col = COL_TEXT
                    bold = False
        else:
            col = COL_TEXT
            bold = False
        tokens.append((text, col, bold))
    return tokens


def draw_dashed_rounded_rect(draw, box, radius, outline, width=4, dash=14, gap=10):
    """Draw a crisp dashed rounded rectangle (app-screenshots annotateBox style)."""
    x0, y0, x1, y1 = box
    r = min(radius, (x1 - x0) / 2, (y1 - y0) / 2)

    # Build polyline points around the rounded rectangle perimeter
    pts = []
    # Top edge
    pts.append((x0 + r, y0))
    pts.append((x1 - r, y0))
    # Top-right corner
    for a in range(-90, 1, 10):
        rad = math.radians(a)
        pts.append((x1 - r + r * math.cos(rad), y0 + r + r * math.sin(rad)))
    # Right edge
    pts.append((x1, y1 - r))
    # Bottom-right corner
    for a in range(0, 91, 10):
        rad = math.radians(a)
        pts.append((x1 - r + r * math.cos(rad), y1 - r + r * math.sin(rad)))
    # Bottom edge
    pts.append((x0 + r, y1))
    # Bottom-left corner
    for a in range(90, 181, 10):
        rad = math.radians(a)
        pts.append((x0 + r + r * math.cos(rad), y1 - r + r * math.sin(rad)))
    # Left edge
    pts.append((x0, y0 + r))
    # Top-left corner
    for a in range(180, 271, 10):
        rad = math.radians(a)
        pts.append((x0 + r + r * math.cos(rad), y0 + r + r * math.sin(rad)))

    # Walk perimeter and draw dash segments
    cycle = dash + gap
    dist_acc = 0.0
    for i in range(len(pts) - 1):
        ax, ay = pts[i]
        bx, by = pts[i + 1]
        seg_len = math.hypot(bx - ax, by - ay)
        if seg_len < 1e-6:
            continue
        pos = 0.0
        while pos < seg_len:
            in_cycle = (dist_acc + pos) % cycle
            if in_cycle < dash:
                step = min(dash - in_cycle, seg_len - pos)
                t0 = pos / seg_len
                t1 = (pos + step) / seg_len
                p0 = (ax + (bx - ax) * t0, ay + (by - ay) * t0)
                p1 = (ax + (bx - ax) * t1, ay + (by - ay) * t1)
                draw.line([p0, p1], fill=outline, width=width)
                pos += step
            else:
                step = min(cycle - in_cycle, seg_len - pos)
                pos += step
        dist_acc += seg_len


def draw_callout_badge(draw, cx, cy, num_str, rgb, radius=28):
    """Draw circular numbered callout badge (app-screenshots style)."""
    # Subtle dark shadow
    draw.ellipse(
        [cx - radius - 2, cy - radius + 3, cx + radius + 2, cy + radius + 7],
        fill=(0, 0, 0, 110),
    )
    # White outer ring
    draw.ellipse(
        [cx - radius - 5, cy - radius - 5, cx + radius + 5, cy + radius + 5],
        fill=(255, 255, 255, 255),
    )
    # Colored circle
    draw.ellipse(
        [cx - radius, cy - radius, cx + radius, cy + radius],
        fill=rgb + (255,),
    )
    font_b = ImageFont.truetype(POPPINS_BOLD, int(radius * 1.18))
    bbox = draw.textbbox((0, 0), num_str, font=font_b)
    tw = bbox[2] - bbox[0]
    th = bbox[3] - bbox[1]
    draw.text(
        (cx - tw / 2 - bbox[0], cy - th / 2 - bbox[1] - 1),
        num_str,
        font=font_b,
        fill=(255, 255, 255, 255),
    )


def render_code_card(spec):
    """Render a 2x-retina 1760x1520 annotated Dark IDE code window."""
    W, H = 1760, 1520
    pad = 22
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))

    # Drop shadow
    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sdraw = ImageDraw.Draw(shadow)
    sdraw.rounded_rectangle(
        [pad, pad + 8, W - pad, H - pad + 8], radius=38, fill=(8, 12, 22, 130)
    )
    shadow = shadow.filter(ImageFilter.GaussianBlur(14))
    img.alpha_composite(shadow)

    # Main IDE container
    card = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(card)
    x0, y0, x1, y1 = pad, pad, W - pad, H - pad
    draw.rounded_rectangle([x0, y0, x1, y1], radius=34, fill=COL_BG, outline=COL_BORDER, width=3)

    # Titlebar chrome
    chrome_h = 104
    draw.rounded_rectangle([x0 + 2, y0 + 2, x1 - 2, y0 + chrome_h], radius=32, fill=COL_CHROME)
    draw.rectangle([x0 + 2, y0 + chrome_h - 32, x1 - 2, y0 + chrome_h], fill=COL_CHROME)
    draw.line([(x0 + 2, y0 + chrome_h), (x1 - 2, y0 + chrome_h)], fill=(42, 54, 78, 255), width=2)

    # Traffic lights
    dots = [(255, 95, 86), (255, 189, 46), (39, 201, 63)]
    for idx, col in enumerate(dots):
        cx = x0 + 52 + idx * 38
        cy = y0 + chrome_h // 2
        draw.ellipse([cx - 11, cy - 11, cx + 11, cy + 11], fill=col + (255,))

    # Active filename tab
    f_tab = ImageFont.truetype(POPPINS_BOLD, 28)
    f_pill = ImageFont.truetype(POPPINS_SEMI, 23)
    tab_x = x0 + 188
    tab_txt = spec["filename"]
    tb = draw.textbbox((0, 0), tab_txt, font=f_tab)
    tab_w = (tb[2] - tb[0]) + 72
    draw.rounded_rectangle(
        [tab_x, y0 + 20, tab_x + tab_w, y0 + chrome_h - 14],
        radius=16,
        fill=(17, 22, 34, 255),
        outline=(64, 82, 114, 255),
        width=2,
    )
    # Small orange accent bar on top of active tab
    draw.rounded_rectangle(
        [tab_x + 14, y0 + 20, tab_x + tab_w - 14, y0 + 26],
        radius=3,
        fill=(252, 100, 3, 255),
    )
    draw.text((tab_x + 36, y0 + 36), tab_txt, font=f_tab, fill=(248, 250, 252, 255))

    # Right pill badge ("JAVA 11 | CORE LOGIC")
    pill_txt = spec["badge"]
    pb = draw.textbbox((0, 0), pill_txt, font=f_pill)
    pill_w = (pb[2] - pb[0]) + 44
    px1 = x1 - 36
    px0 = px1 - pill_w
    draw.rounded_rectangle(
        [px0, y0 + 27, px1, y0 + chrome_h - 27],
        radius=22,
        fill=(252, 100, 3, 62),
        outline=(252, 100, 3, 235),
        width=2,
    )
    draw.text((px0 + 22, y0 + 36), pill_txt, font=f_pill, fill=(255, 198, 150, 255))

    # Footer bar
    footer_h = 74
    fy0 = y1 - footer_h
    draw.rounded_rectangle([x0 + 2, fy0, x1 - 2, y1 - 2], radius=32, fill=COL_FOOTER)
    draw.rectangle([x0 + 2, fy0, x1 - 2, fy0 + 32], fill=COL_FOOTER)
    draw.line([(x0 + 2, fy0), (x1 - 2, fy0)], fill=(42, 54, 78, 255), width=2)

    f_foot = ImageFont.truetype(POPPINS_SEMI, 23)
    draw.ellipse([x0 + 40, fy0 + 28, x0 + 58, fy0 + 46], fill=(16, 185, 129, 255))
    draw.text((x0 + 72, fy0 + 21), spec["footer_left"], font=f_foot, fill=(203, 213, 225, 255))
    frb = draw.textbbox((0, 0), spec["footer_right"], font=f_foot)
    draw.text(
        (x1 - 40 - (frb[2] - frb[0]), fy0 + 21),
        spec["footer_right"],
        font=f_foot,
        fill=(148, 163, 184, 255),
    )

    # Code area geometry
    lines = spec["lines"]
    n_lines = len(lines)
    code_top = y0 + chrome_h + 34
    code_bot = fy0 - 30
    avail_h = code_bot - code_top
    line_h = avail_h / max(n_lines, 1)

    font_size = spec.get("font_size", 35)
    f_code_reg = ImageFont.truetype(CONSOLA_REG, font_size)
    f_code_bold = ImageFont.truetype(CONSOLA_BOLD, font_size)
    f_lnum = ImageFont.truetype(CONSOLA_REG, int(font_size * 0.80))

    gutter_x = x0 + 42
    code_x = x0 + 124

    # Draw callout dashed highlight boxes FIRST (underneath text so text stays 100% crisp)
    overlay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    odraw = ImageDraw.Draw(overlay)
    box_left = x0 + 106
    box_right = x1 - 54

    badge_positions = []
    for callout in spec["callouts"]:
        num = callout["num"]
        s_line = callout["start"]  # 1-indexed inclusive
        e_line = callout["end"]    # 1-indexed inclusive
        rgb, rgba_fill = CALLOUT_COLORS[num]
        by0 = int(code_top + (s_line - 1) * line_h - 6)
        by1 = int(code_top + e_line * line_h + 4)
        odraw.rounded_rectangle([box_left, by0, box_right, by1], radius=18, fill=rgba_fill)
        draw_dashed_rounded_rect(
            odraw, (box_left, by0, box_right, by1), radius=18, outline=rgb + (235,), width=4, dash=16, gap=10
        )
        # Badge docked at top-right corner of the dashed highlight box
        badge_positions.append((box_right - 4, by0 + (by1 - by0) // 2, str(num), rgb))

    card.alpha_composite(overlay)
    draw = ImageDraw.Draw(card)

    # Render each line with line number + syntax highlighting
    for idx, line_text in enumerate(lines):
        ly = code_top + idx * line_h + (line_h - font_size) * 0.36
        # Line number
        lnum_str = f"{idx + 1:02d}"
        draw.text((gutter_x, ly + 3), lnum_str, font=f_lnum, fill=COL_GUTTER)
        # Syntax tokens
        cx = code_x
        for tok, col, is_bold in tokenize_java(line_text):
            fnt = f_code_bold if is_bold else f_code_reg
            draw.text((cx, ly), tok, font=fnt, fill=col)
            cx += draw.textlength(tok, font=fnt)

    # Draw numbered badges ON TOP so they pop sharply
    for bx, by, num_str, rgb in badge_positions:
        draw_callout_badge(draw, bx, by, num_str, rgb, radius=29)

    img.alpha_composite(card)
    out_path = os.path.join(OUT_DIR, spec["out_name"])
    img.save(out_path, "PNG")
    print(f"Saved code card: {out_path} ({img.size})")


def render_annotated_phone(spec):
    """Apply app-screenshots style dashed focus callout + pill badge directly onto iPhone PNG."""
    src_path = os.path.join(ASSETS_DIR, spec["src_phone"])
    base = Image.open(src_path).convert("RGBA")
    W, H = base.size  # 924 x 1746

    overlay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    odraw = ImageDraw.Draw(overlay)

    bx0, by0, bx1, by1 = spec["box"]
    rgb = spec["color"]
    # Soft outer glow + translucent highlight fill
    odraw.rounded_rectangle([bx0, by0, bx1, by1], radius=26, fill=rgb + (34,))
    draw_dashed_rounded_rect(
        odraw, (bx0, by0, bx1, by1), radius=26, outline=(255, 255, 255, 240), width=11, dash=22, gap=14
    )
    draw_dashed_rounded_rect(
        odraw, (bx0, by0, bx1, by1), radius=26, outline=rgb + (255,), width=6, dash=22, gap=14
    )

    # Crisp floating pill label straddling top edge of dashed box (zero collision with UI above)
    label = spec["label"]
    f_lbl = ImageFont.truetype(POPPINS_BOLD, 25)
    tb = odraw.textbbox((0, 0), label, font=f_lbl)
    tw = tb[2] - tb[0]
    th = tb[3] - tb[1]
    pill_w = tw + 38
    pill_h = th + 22
    px = spec.get("pill_x", bx0 + (bx1 - bx0 - pill_w) // 2)
    px = max(116, min(W - 116 - pill_w, px))
    if spec.get("pill_pos", "straddle_top") == "straddle_top":
        py = by0 - pill_h // 2 - 4
    elif spec.get("pill_pos") == "top":
        py = by0 - pill_h - 10
    else:
        py = by1 - pill_h // 2 + 4

    # Shadow under pill
    odraw.rounded_rectangle(
        [px, py + 5, px + pill_w, py + pill_h + 5], radius=pill_h // 2, fill=(0, 0, 0, 125)
    )
    # White border + colored fill
    odraw.rounded_rectangle(
        [px - 4, py - 4, px + pill_w + 4, py + pill_h + 4],
        radius=(pill_h + 8) // 2,
        fill=(255, 255, 255, 255),
    )
    odraw.rounded_rectangle(
        [px, py, px + pill_w, py + pill_h],
        radius=pill_h // 2,
        fill=rgb + (255,),
    )
    odraw.text(
        (px + 19 - tb[0], py + 10 - tb[1]),
        label,
        font=f_lbl,
        fill=(255, 255, 255, 255),
    )

    # Small circular connector dot on corner of box
    if spec.get("badge_num"):
        draw_callout_badge(odraw, bx1 - 12, by0 + 12, spec["badge_num"], rgb, radius=32)

    base.alpha_composite(overlay)
    out_path = os.path.join(OUT_DIR, spec["out_name"])
    base.save(out_path, "PNG")
    print(f"Saved annotated phone: {out_path} ({base.size})")


CODE_CARDS = [
    {
        "out_name": "code_sensor_1_gps.png",
        "filename": "MainActivity.java",
        "badge": "SENSOR 01 | GPS",
        "footer_left": "FusedLocationProviderClient | Fallback: LocationManager",
        "footer_right": "Java 11 | Lifecycle Safe",
        "font_size": 34,
        "lines": [
            "// onResume(): minta lokasi presisi tinggi (10 dtk / 15 m)",
            "LocationRequest req = new LocationRequest.Builder(",
            "    Priority.PRIORITY_HIGH_ACCURACY, 10_000L)",
            "    .setMinUpdateDistanceMeters(15f).build();",
            "fusedLocationClient.requestLocationUpdates(",
            "    req, fusedLocationCallback, Looper.getMainLooper());",
            "",
            "// applyGpsLocation(): filter fix terbaik & update cuaca",
            "boolean ok = repository.updateGpsFixIfBetter(",
            "    lat, lon, accuracy, fixTimeMs, sourceLabel);",
            "if (ok && SantapRepository.haversineMeters(",
            "        lastWeatherLat, lastWeatherLon, lat, lon)",
            "        >= WEATHER_REFRESH_DISTANCE_M) {",
            "    repository.refreshWeatherAsync(this, true);",
            "}",
            "",
            "// onPause(): stop listener GPS agar baterai tetap hemat",
            "fusedLocationClient.removeLocationUpdates(",
            "    fusedLocationCallback);",
        ],
        "callouts": [
            {"num": 1, "start": 2, "end": 6},
            {"num": 2, "start": 9, "end": 15},
            {"num": 3, "start": 18, "end": 19},
        ],
    },
    {
        "out_name": "code_sensor_2_accel.png",
        "filename": "ShakeDetector.java",
        "badge": "SENSOR 02 | ACCEL",
        "footer_left": "Sensor.TYPE_ACCELEROMETER | SENSOR_DELAY_UI",
        "footer_right": "Java 11 | Anti-False-Trigger",
        "font_size": 34,
        "lines": [
            "// Low-Pass Filter: isolasi gravitasi bumi (9.8 m/s2)",
            "gravity[0] = 0.8f * gravity[0] + 0.2f * x;",
            "gravity[1] = 0.8f * gravity[1] + 0.2f * y;",
            "gravity[2] = 0.8f * gravity[2] + 0.2f * z;",
            "float lx = x - gravity[0], ly = y - gravity[1];",
            "float lz = z - gravity[2];",
            "lastLinearMagnitude = (float) Math.sqrt(",
            "    lx * lx + ly * ly + lz * lz);",
            "",
            "// Wajib 2 puncak >= 12.0 m/s2 dalam jendela 550 ms",
            "if (timestampMs < cooldownUntilMs) return false;",
            "if (lastLinearMagnitude < SHAKE_THRESHOLD_MS2) return false;",
            "if ((timestampMs - lastPeakMs) >= MIN_PEAK_GAP_MS) {",
            "    peakCount++; lastPeakMs = timestampMs;",
            "}",
            "",
            "// Valid: kunci cooldown 1000 ms & buka Pilihan Acak!",
            "if (peakCount >= REQUIRED_PEAKS) {",
            "    cooldownUntilMs = timestampMs + SHAKE_COOLDOWN_MS;",
            "    return true;",
            "}",
        ],
        "callouts": [
            {"num": 1, "start": 2, "end": 8},
            {"num": 2, "start": 11, "end": 15},
            {"num": 3, "start": 18, "end": 21},
        ],
    },
    {
        "out_name": "code_sensor_3_light.png",
        "filename": "SantapRepository.java",
        "badge": "SENSOR 03 | LIGHT",
        "footer_left": "Sensor.TYPE_LIGHT | Auto Dark Mode Hysteresis",
        "footer_right": "Java 11 | Zero Flicker",
        "font_size": 34,
        "lines": [
            "// MainActivity.java: baca Lux (SENSOR_DELAY_UI)",
            "public void onSensorChanged(SensorEvent event) {",
            "    if (event.sensor.getType() == Sensor.TYPE_LIGHT)",
            "        repository.applyAmbientLightReading(",
            "            MainActivity.this, event.values[0]);",
            "}",
            "",
            "// SantapRepository.java: Hysteresis 3 zona cahaya",
            "public static int resolveHysteresisNightMode(",
            "        float lux, int currentMode) {",
            "    if (lux < 10f) return AppCompatDelegate.MODE_NIGHT_YES;",
            "    if (lux > 80f) return AppCompatDelegate.MODE_NIGHT_NO;",
            "    return currentMode; // deadband 10-80 Lux",
            "}",
            "",
            "// Dwell debounce 1200 ms sebelum ubah tema & simpan",
            "if (now - pendingNightModeSinceMs >= LUX_THEME_DWELL_MS) {",
            "    AppCompatDelegate.setDefaultNightMode(nextMode);",
            "    prefs.edit().putInt(KEY_NIGHT_MODE, nextMode).apply();",
            "}",
        ],
        "callouts": [
            {"num": 1, "start": 2, "end": 6},
            {"num": 2, "start": 9, "end": 14},
            {"num": 3, "start": 17, "end": 20},
        ],
    },
    {
        "out_name": "code_sensor_4_compass.png",
        "filename": "PlaceDetailActivity.java",
        "badge": "SENSOR 04 | COMPASS",
        "footer_left": "TYPE_MAGNETIC_FIELD + ACCEL | Zero-Allocation Arrays",
        "footer_right": "Java 11 | Smooth 360 deg",
        "font_size": 32,
        "lines": [
            "// Fusi Accelerometer + Magnetometer (array pre-allocated)",
            "boolean ok = SensorManager.getRotationMatrix(",
            "    rotationMatrix, null, accelReading, magnetReading);",
            "if (ok) SensorManager.getOrientation(",
            "    rotationMatrix, orientationAngles);",
            "",
            "// Azimuth 0-360 deg + Low-Pass sudut terpendek",
            "float rawAz = ((float) Math.toDegrees(",
            "    orientationAngles[0]) + 360f) % 360f;",
            "float diff = ((rawAz - smoothedAzimuth + 540f)",
            "    % 360f) - 180f;",
            "smoothedAzimuth = (smoothedAzimuth",
            "    + 0.18f * diff + 360f) % 360f;",
            "",
            "// Putar jarum arah restoran & orientasi peta OSMDroid",
            "targetBearing = (userLoc.bearingTo(placeLoc) + 360f) % 360f;",
            "float needle = (targetBearing - smoothedAzimuth + 360f) % 360f;",
            "ivCompassNeedle.setRotation(needle);",
            "mapView.setMapOrientation(-smoothedAzimuth);",
        ],
        "callouts": [
            {"num": 1, "start": 2, "end": 5},
            {"num": 2, "start": 8, "end": 13},
            {"num": 3, "start": 16, "end": 19},
        ],
    },
]

PHONE_SPECS = [
    {
        "out_name": "phone_sensor_1_gps.png",
        "src_phone": "iphone_map_dual.png",
        "box": (122, 912, 804, 1446),
        "color": (252, 100, 3),
        "label": "LIVE GPS & RUTE 1.3 KM",
        "pill_pos": "straddle_top",
        "pill_x": 144,
    },
    {
        "out_name": "phone_sensor_2_accel.png",
        "src_phone": "iphone_shake.png",
        "box": (128, 696, 796, 892),
        "color": (252, 100, 3),
        "label": "SHAKE TERDETEKSI",
        "pill_pos": "straddle_top",
    },
    {
        "out_name": "phone_sensor_3_light.png",
        "src_phone": "iphone_sensor.png",
        "box": (128, 502, 796, 742),
        "color": (16, 185, 129),
        "label": "LUX HYSTERESIS GAUGE",
        "pill_pos": "straddle_top",
    },
    {
        "out_name": "phone_sensor_4_compass.png",
        "src_phone": "iphone_map_dual.png",
        "box": (564, 524, 804, 794),
        "color": (56, 189, 248),
        "label": "KOMPAS 360° LIVE",
        "pill_pos": "straddle_top",
        "pill_x": 506,
    },
]


def main():
    for spec in CODE_CARDS:
        render_code_card(spec)
    for pspec in PHONE_SPECS:
        render_annotated_phone(pspec)
    print("ALL 8 ASSETS RENDERED SUCCESSFULLY.")


if __name__ == "__main__":
    main()
