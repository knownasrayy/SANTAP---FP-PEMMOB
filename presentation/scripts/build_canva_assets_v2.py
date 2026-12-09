"""
Build v2 upgraded Canva assets using REAL official Poppins TTF fonts,
matching Slides 2-4 design motifs (numbered orange timelines, Slide-3 orange-header cards,
alternating cards, chamfered orange banner overlays) with ZERO em dashes (U+2014).
"""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib import font_manager
from matplotlib.patches import FancyBboxPatch

WORKSPACE = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
PPT_ASSETS = os.path.join(WORKSPACE, "presentation", "assets")
FONT_DIR = os.path.join(WORKSPACE, "presentation", "fonts")
OUT_DIR = os.path.join(WORKSPACE, "presentation", "canva_assets_v2")
os.makedirs(OUT_DIR, exist_ok=True)

# Register Poppins with Matplotlib
for fn in os.listdir(FONT_DIR):
    if fn.endswith(".ttf"):
        font_manager.fontManager.addfont(os.path.join(FONT_DIR, fn))
plt.rcParams["font.family"] = "Poppins"

# Exact Canva Deck Palette
ORANGE = "#fc6403"
ORANGE_RGB = (252, 100, 3, 255)
ORANGE_DEEP = "#d94e00"
ORANGE_DEEP_RGB = (217, 78, 0, 255)
ORANGE_LIGHT = "#fff4eb"
ORANGE_LIGHT_RGB = (255, 244, 235, 255)
ORANGE_BORDER_RGB = (255, 166, 102, 255)
EMERALD = "#1f7a63"
EMERALD_RGB = (31, 122, 99, 255)
ESPRESSO = "#2b1b12"
ESPRESSO_RGB = (43, 27, 18, 255)
MUTED_RGB = (92, 68, 54, 255)
WHITE_RGB = (255, 255, 255, 255)


def poppins(size, weight="Regular"):
    path = os.path.join(FONT_DIR, f"Poppins-{weight}.ttf")
    return ImageFont.truetype(path, size)


def draw_wrapped(draw, text, x, y, max_w, font, fill, line_gap=1.28):
    words = text.split()
    lines, cur = [], ""
    for w in words:
        test = (cur + " " + w).strip()
        if draw.textlength(test, font=font) <= max_w:
            cur = test
        else:
            if cur:
                lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    bbox = font.getbbox("Ag")
    lh = int((bbox[3] - bbox[1]) * line_gap)
    cy = y
    for ln in lines:
        draw.text((x, cy), ln, font=font, fill=fill)
        cy += lh
    return cy


def draw_slide3_card(draw, x, y, w, h, header_text, body_lines, hdr_h=72, hdr_col=ORANGE_RGB):
    """Draw a card matching Canva Slide 3's signature rounded orange header + orange-outlined white body."""
    draw.rounded_rectangle([x, y + 18, x + w, y + h], radius=28, fill=WHITE_RGB, outline=ORANGE_RGB, width=4)
    draw.rounded_rectangle([x, y, x + w, y + hdr_h], radius=26, fill=hdr_col)
    fh = poppins(27, "Bold")
    tw = draw.textlength(header_text, font=fh)
    draw.text((x + (w - tw) / 2, y + (hdr_h - 32) / 2), header_text, font=fh, fill=WHITE_RGB)
    cy = y + hdr_h + 22
    for lead, rest in body_lines:
        if lead:
            cy = draw_wrapped(draw, lead, x + 28, cy, w - 56, poppins(23, "Bold"), ORANGE_RGB, 1.24)
            cy += 4
        if rest:
            cy = draw_wrapped(draw, rest, x + 28, cy, w - 56, poppins(22, "Regular"), ESPRESSO_RGB, 1.30)
            cy += 12


def build_slide5_left_timeline():
    """Slide 2 style numbered orange timeline filling left side of Slide 5 cleanly (no dead gap)."""
    W, H = 820, 690
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # Vertical connector line like Slide 2
    d.rectangle([40, 48, 50, 560], fill=ORANGE_RGB)

    steps = [
        ("1", "GPS + Peta OSMDroid (36 POI Surabaya)",
         "Menampilkan 36 kuliner lokal dari Room DB dengan pin skor AI (Hijau >=75, Kuning 50-74) dan filter radius 500m hingga 3km."),
        ("2", "Dual-Mode ETA (OSRM) & Fallback Kampus",
         "Bandingkan waktu Jalan Kaki vs Motor secara bersamaan + saran hujan, serta fallback koordinat ITS Surabaya saat sinyal gedung lemah."),
        ("3", "Accelerometer Shake-to-SANTAP",
         "ShakeDetector.java memakai Low-Pass Gravity Filter (Delta g > 12.0 m/s2, 2 puncak < 700 ms, debounce 1000 ms) untuk acak ulang Top-6."),
    ]
    sy = 14
    for num, title, desc in steps:
        d.ellipse([12, sy, 78, sy + 66], fill=ORANGE_RGB)
        fn = poppins(34, "ExtraBold")
        nw = d.textlength(num, font=fn)
        d.text((45 - nw / 2, sy + 12), num, font=fn, fill=WHITE_RGB)
        d.text((102, sy + 6), title, font=poppins(27, "Bold"), fill=ORANGE_RGB)
        draw_wrapped(d, desc, 102, sy + 52, W - 118, poppins(22, "Regular"), ESPRESSO_RGB, 1.32)
        sy += 232

    out = os.path.join(OUT_DIR, "s5_left_timeline.png")
    im.save(out)
    print("Built:", out)


def build_slide5_right_visual():
    """Slide 5 right visual: Crisp Poppins Shake waveform + iPhone Shake mockup."""
    fig, ax = plt.subplots(figsize=(6.2, 3.3), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")
    ax.set_facecolor("#FFF8F2")
    t = np.linspace(0, 3.0, 400)
    sig = 0.8 + 0.35 * np.sin(8 * t) + 0.15 * np.cos(17 * t)
    sig += 14.5 * np.exp(-((t - 0.85) / 0.08) ** 2)
    sig += 13.8 * np.exp(-((t - 1.28) / 0.09) ** 2)
    sig += 12.6 * np.exp(-((t - 1.75) / 0.08) ** 2)

    ax.axvspan(1.28, 2.28, color="#FFE0C7", alpha=0.80, label="Debounce 1000 ms")
    ax.axhline(12.0, color=ORANGE_DEEP, linestyle="--", linewidth=1.8, label="Ambang Delta g > 12.0 m/s2")
    ax.plot(t, sig, color=ORANGE, linewidth=2.5)
    ax.scatter([0.85, 1.28], [15.4, 14.6], color=EMERALD, s=62, zorder=5)
    ax.annotate("Peak 1", xy=(0.85, 15.5), xytext=(0.35, 16.8), fontsize=8.5, fontweight="bold", color=EMERALD)
    ax.annotate("Peak 2: Trigger!", xy=(1.28, 14.7), xytext=(1.42, 16.5), fontsize=8.5, fontweight="bold", color=ORANGE_DEEP,
                arrowprops=dict(arrowstyle="->", color=ORANGE_DEEP, lw=1.3))
    ax.set_ylim(0, 19.2)
    ax.set_xlim(0, 3.0)
    ax.set_xlabel("Waktu (detik)", fontsize=8.5, fontweight="bold", color=ESPRESSO)
    ax.set_ylabel("Delta g (m/s2)", fontsize=8.5, fontweight="bold", color=ESPRESSO)
    ax.set_title("Low-Pass Gravity Filter: ShakeDetector.java", fontsize=10, fontweight="bold", color=ORANGE, loc="left")
    ax.legend(loc="lower right", fontsize=7.5, frameon=True, facecolor="#FFFFFF")
    ax.grid(True, linestyle=":", alpha=0.45, color="#FFB07A")
    for s in ["top", "right"]:
        ax.spines[s].set_visible(False)
    plt.tight_layout()
    wf_tmp = os.path.join(OUT_DIR, "_tmp_wf2.png")
    fig.savefig(wf_tmp, dpi=240)
    plt.close(fig)

    W, H = 1360, 1180
    c = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(c)
    wf = Image.open(wf_tmp).convert("RGBA").resize((760, 405), Image.LANCZOS)
    d.rounded_rectangle([8, 28, 784, 456], radius=28, fill=WHITE_RGB, outline=ORANGE_RGB, width=4)
    c.alpha_composite(wf, (16, 40))

    # Bottom-left Slide-3-style card for Map Specs
    draw_slide3_card(
        d, 8, 495, 776, 650,
        "SPESIFIKASI PETA & SENSOR GERAK",
        [
            ("Pin Warna Skor AI:", "Hijau >= 75 (Sangat Cocok)  |  Kuning 50-74  |  Abu-abu < 50"),
            ("Dual-Mode ETA:", "Perbandingan rute Jalan Kaki vs Motor + tips cuaca hujan"),
            ("Anti False-Trigger:", "2 puncak > 12 m/s² dalam 700 ms + debounce 1000 ms"),
            ("Fallback GPS:", "Koordinat default ITS Surabaya (-7.2575, 112.7521)"),
        ],
        hdr_h=68,
    )

    p_shake = Image.open(os.path.join(PPT_ASSETS, "iphone_shake.png")).convert("RGBA")
    ph = 1130
    pw = int(ph * p_shake.width / p_shake.height)
    c.alpha_composite(p_shake.resize((pw, ph), Image.LANCZOS), (W - pw + 12, 22))
    out = os.path.join(OUT_DIR, "s5_right_visual.png")
    c.save(out)
    os.remove(wf_tmp)
    print("Built:", out)


def build_slide6_lux_and_compass():
    """Slide 6 left rich Lux cards + Open-Meteo strip, and Slide 6 right structured Compass cards."""
    # Left visual (filling y=430..945 nicely)
    W, H = 980, 520
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)

    # Top pill bar: Open-Meteo Live Context
    d.rounded_rectangle([0, 0, W, 86], radius=24, fill=ORANGE_LIGHT_RGB, outline=ORANGE_RGB, width=3)
    d.rounded_rectangle([14, 14, 260, 72], radius=20, fill=ORANGE_RGB)
    d.text((34, 27), "OPEN-METEO API", font=poppins(23, "Bold"), fill=WHITE_RGB)
    d.text((280, 28), "Cuaca & siang/malam real-time (tanpa API key + cache offline)", font=poppins(20, "Medium"), fill=ESPRESSO_RGB)

    # 4 taller Lux Hysteresis cards
    zones = [
        ("< 10 Lux", "DARK MODE", "Otomatis redup\n+ boost kuliner\nmalam hangat", (38, 34, 32, 255), WHITE_RGB, (255, 146, 66, 255)),
        ("10 - 80 Lux", "DEADBAND", "Pertahankan tema\nsaat ini agar\nlayar anti-flicker", ORANGE_LIGHT_RGB, ESPRESSO_RGB, ORANGE_RGB),
        ("> 80 Lux", "LIGHT MODE", "Tema terang\notomatis + mode\nsiang normal", (255, 231, 210, 255), (125, 42, 0, 255), ORANGE_RGB),
        ("> 1000 Lux", "SIANG TERIK", "Boost ruang\nindoor ber-AC &\nminuman segar", ORANGE_RGB, WHITE_RGB, ORANGE_DEEP_RGB),
    ]
    cw = 232
    gap = 17
    for i, (rng, ttl, desc, bg, fg, acc) in enumerate(zones):
        x = i * (cw + gap)
        y = 114
        ch = 396
        d.rounded_rectangle([x, y, x + cw, y + ch], radius=26, fill=bg, outline=acc, width=4)
        pill_bg = WHITE_RGB if bg == ORANGE_RGB else acc
        pill_fg = ORANGE_RGB if bg == ORANGE_RGB else WHITE_RGB
        d.rounded_rectangle([x + 18, y + 26, x + cw - 18, y + 84], radius=22, fill=pill_bg)
        fr = poppins(24, "ExtraBold")
        rw = d.textlength(rng, font=fr)
        d.text((x + (cw - rw) / 2, y + 39), rng, font=fr, fill=pill_fg)

        ft = poppins(24, "Bold")
        tw = d.textlength(ttl, font=ft)
        d.text((x + (cw - tw) / 2, y + 122), ttl, font=ft, fill=fg)

        lines = desc.split("\n")
        fy = y + 190
        fd = poppins(18, "Medium")
        for ln in lines:
            lw = d.textlength(ln, font=fd)
            d.text((x + (cw - lw) / 2, fy), ln, font=fd, fill=fg)
            fy += 32

    out_l = os.path.join(OUT_DIR, "s6_lux_cards.png")
    im.save(out_l)
    print("Built:", out_l)

    # Right orange panel structured white-accent cards for Compass 360
    WR, HR = 660, 620
    imr = Image.new("RGBA", (WR, HR), (0, 0, 0, 0))
    dr = ImageDraw.Draw(imr)
    cards = [
        ("01  SENSOR FUSION", "Menggabungkan TYPE_MAGNETIC_FIELD + TYPE_ACCELEROMETER via getRotationMatrix() dan getOrientation()."),
        ("02  RUMUS ROTASI JARUM", "Sudut = (Bearing_Target - Azimuth_HP + 360°) mod 360°\nArray matriks dipakai ulang (zero allocation)."),
        ("03  INTEGRASI PLACEDETAIL", "Jarum kompas berputar langsung di Peta & Detail bersama kartu 'Pesan Apa di Sini?', Bagikan, dan Navigasi."),
    ]
    cy = 0
    for head, body in cards:
        dr.rounded_rectangle([0, cy, WR, cy + 190], radius=26, fill=(255, 255, 255, 245))
        dr.rounded_rectangle([22, cy + 20, 365, cy + 66], radius=18, fill=ORANGE_RGB)
        dr.text((40, cy + 29), head, font=poppins(22, "Bold"), fill=WHITE_RGB)
        draw_wrapped(dr, body, 24, cy + 82, WR - 48, poppins(21, "Regular"), ESPRESSO_RGB, 1.30)
        cy += 212
    out_r = os.path.join(OUT_DIR, "s6_compass_cards.png")
    imr.save(out_r)
    print("Built:", out_r)


def build_slide7_3tier_bento():
    """Slide 7 full-width 3-Column Bento Architecture Cards matching Slide 3's rounded orange-header style."""
    W, H = 1660, 560
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)

    cols = [
        ("TIER 0 : INSTAN (< 3 ms)", "OfflineMoodLexicon", EMERALD_RGB, [
            "0 panggilan API (100% lokal di perangkat)",
            "Deteksi negasi Bahasa Indonesia ('tidak pedas', 'jangan jauh')",
            "Langsung aktif untuk 5 emoji mood cepat",
        ]),
        ("TIER 1 : ON-DEVICE ML (1.47 ms)", "Kaggle TF-IDF + LogReg", ORANGE_DEEP_RGB, [
            "Model santap_trained_model.json hanya 152.6 KB",
            "5-Fold CV Macro-F1 85.15% (IndoNLU EmoT + kuliner)",
            "Parity 10/10 identik Python vs Java 11 (selisih 0.000005)",
        ]),
        ("TIER 2 : LIVE CLOUD AI", "Gemini 3.5 Flash + Guard", ESPRESSO_RGB, [
            "Balasan personal Surabaya + 6 alasan unik per POI",
            "3 follow-up chips, input suara & taste learning",
            "ID-Grounding Guard anti-halusinasi + timeout 14 dtk",
        ]),
    ]
    cw = 516
    gap = 56
    for i, (badge, sub, acc, bullets) in enumerate(cols):
        x = i * (cw + gap)
        # White rounded card
        d.rounded_rectangle([x, 0, x + cw, 456], radius=30, fill=WHITE_RGB)
        d.rounded_rectangle([x + 18, 18, x + cw - 18, 86], radius=22, fill=acc)
        fb = poppins(23, "Bold")
        bw = d.textlength(badge, font=fb)
        d.text((x + (cw - bw) / 2, 36), badge, font=fb, fill=WHITE_RGB)

        d.text((x + 28, 108), sub, font=poppins(30, "ExtraBold"), fill=ORANGE_RGB)
        by = 166
        for btxt in bullets:
            d.ellipse([x + 28, by + 11, x + 42, by + 25], fill=ORANGE_RGB)
            by = draw_wrapped(d, btxt, x + 58, by, cw - 86, poppins(22, "Regular"), ESPRESSO_RGB, 1.30)
            by += 14

        if i < 2:
            ax = x + cw + 12
            ay = 225
            d.line([(ax, ay), (ax + 26, ay)], fill=WHITE_RGB, width=7)
            d.polygon([(ax + 36, ay), (ax + 18, ay - 14), (ax + 18, ay + 14)], fill=WHITE_RGB)

    # Bottom full-width dark espresso security/fallback strip
    d.rounded_rectangle([0, 484, W, 556], radius=24, fill=ESPRESSO_RGB)
    strip = "KEAMANAN & FALLBACK :   API Key via BuildConfig (0 Hardcoded Secret)   |   Pipeline Offline 9 ms   |   Zero Single Point of Failure"
    fs = poppins(23, "SemiBold")
    sw = d.textlength(strip, font=fs)
    d.text(((W - sw) / 2, 504), strip, font=fs, fill=WHITE_RGB)

    out = os.path.join(OUT_DIR, "s7_3tier_bento.png")
    im.save(out)
    print("Built:", out)


def build_slide8_kpi_and_cm():
    """Slide 8 left: 2x2 Orange-Header KPI Grid (Slide 3 style) + Right: Clean Confusion Matrix (NO EM DASH!)."""
    # Left 2x2 KPI Grid
    W, H = 810, 490
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    kpis = [
        (0, 0, "85.15%", "Macro-F1 (5-Fold CV)", "Kaggle TF-IDF 152.6 KB", ORANGE_RGB),
        (420, 0, "10 / 10", "Parity Java 11", "Delta max 0.000005 | 1.47 ms", EMERALD_RGB),
        (0, 255, "100%", "Live Gemini Evals", "7/7 trace lulus ID-grounding", ORANGE_DEEP_RGB),
        (420, 255, "60 Uji", "Synthetic Stress Suite", "Negasi, budget ketat, ambigu", ESPRESSO_RGB),
    ]
    cw, ch = 390, 230
    for kx, ky, big, title, sub, acc in kpis:
        d.rounded_rectangle([kx, ky, kx + cw, ky + ch], radius=26, fill=ORANGE_LIGHT_RGB, outline=ORANGE_RGB, width=3)
        d.rounded_rectangle([kx, ky, kx + cw, ky + 66], radius=24, fill=acc)
        ft = poppins(23, "Bold")
        tw = d.textlength(title, font=ft)
        d.text((kx + (cw - tw) / 2, ky + 16), title, font=ft, fill=WHITE_RGB)

        fb = poppins(54, "ExtraBold")
        bw = d.textlength(big, font=fb)
        d.text((kx + (cw - bw) / 2, ky + 82), big, font=fb, fill=acc)

        fs = poppins(20, "Medium")
        sw = d.textlength(sub, font=fs)
        d.text((kx + (cw - sw) / 2, ky + 174), sub, font=fs, fill=MUTED_RGB)

    out_k = os.path.join(OUT_DIR, "s8_kpi_grid.png")
    im.save(out_k)
    print("Built:", out_k)

    # Right: Clean Kaggle Confusion Matrix (crop out old title with em dash, put crisp Poppins title!)
    cm_src = Image.open(os.path.join(WORKSPACE, "kaggle", "outputs", "confusion_matrix_emotion.png")).convert("RGBA")
    cw_raw, ch_raw = cm_src.size
    # Crop top ~11.5% that contained the old "Confusion Matrix — SANTAP Emotion Model" title
    cm_crop = cm_src.crop((0, int(ch_raw * 0.115), cw_raw, ch_raw))

    MW, MH = 1320, 1140
    card = Image.new("RGBA", (MW, MH), (0, 0, 0, 0))
    dc = ImageDraw.Draw(card)
    dc.rounded_rectangle([6, 6, MW - 6, MH - 6], radius=34, fill=WHITE_RGB, outline=ORANGE_RGB, width=5)
    dc.rounded_rectangle([6, 6, MW - 6, 108], radius=32, fill=ORANGE_RGB)
    hdr = "CONFUSION MATRIX : MODEL EMOSI SANTAP (6 KELAS)"
    fh = poppins(32, "Bold")
    hw = dc.textlength(hdr, font=fh)
    dc.text(((MW - hw) / 2, 34), hdr, font=fh, fill=WHITE_RGB)

    sub = "Dataset IndoNLU EmoT + Kuliner Indonesia  |  5-Fold CV Macro-F1: 85.15%"
    fs = poppins(23, "SemiBold")
    sw = dc.textlength(sub, font=fs)
    dc.text(((MW - sw) / 2, 126), sub, font=fs, fill=ESPRESSO_RGB)

    # Fit cropped confusion matrix cleanly
    target_w = MW - 90
    target_h = int(target_w * cm_crop.height / cm_crop.width)
    if target_h > MH - 205:
        target_h = MH - 205
        target_w = int(target_h * cm_crop.width / cm_crop.height)
    cm_fit = cm_crop.resize((target_w, target_h), Image.LANCZOS)
    card.alpha_composite(cm_fit, ((MW - target_w) // 2, 178))

    out_cm = os.path.join(OUT_DIR, "s8_cm_clean.png")
    card.save(out_cm)
    print("Built:", out_cm)


def build_slide9_eq_and_chart():
    """Slide 9 top chamfered orange banner Hero Formula + larger crisp Poppins bar chart."""
    # Hero Equation overlay for top-right orange banner (transparent background, crisp white Poppins!)
    EW, EH = 1280, 250
    eq = Image.new("RGBA", (EW, EH), (0, 0, 0, 0))
    de = ImageDraw.Draw(eq)
    lbl = "FORMULA SKOR KECOCOKAN DETERMINISTIK (0 - 100)"
    de.text((30, 18), lbl, font=poppins(26, "Bold"), fill=(255, 232, 205, 255))
    formula = "S_total = 0.40 Mood + 0.25 Cuaca + 0.15 Cahaya + 0.20 Jarak"
    de.rounded_rectangle([20, 72, EW - 20, 186], radius=28, fill=(255, 255, 255, 245))
    ff = poppins(36, "ExtraBold")
    fw = de.textlength(formula, font=ff)
    de.text(((EW - fw) / 2, 102), formula, font=ff, fill=ORANGE_RGB)
    sub = "Menilai seluruh 36 POI kuliner Surabaya secara real-time di dalam perangkat"
    de.text((30, 204), sub, font=poppins(22, "Medium"), fill=WHITE_RGB)
    out_eq = os.path.join(OUT_DIR, "s9_hero_formula.png")
    eq.save(out_eq)
    print("Built:", out_eq)

    # Larger Poppins weighted bar chart with orange border card
    fig, ax = plt.subplots(figsize=(7.6, 4.9), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")
    ax.set_facecolor("#FFF9F4")
    labels = ["Mood & AI\n(S_mood)", "Cuaca Real-Time\n(S_cuaca)", "Jarak Haversine\n(S_jarak)", "Cahaya & Waktu\n(S_siang_malam)"]
    vals = [40, 25, 20, 15]
    cols = [ORANGE, "#FF8C33", EMERALD, "#FFB347"]
    y = np.arange(len(labels))[::-1]
    bars = ax.barh(y, vals, height=0.58, color=cols, edgecolor="none", zorder=3)
    for bar, v in zip(bars, vals):
        ax.text(v + 1.4, bar.get_y() + bar.get_height() / 2, f"{v}%", va="center", ha="left",
                fontsize=14, fontweight="bold", color=ESPRESSO)
    ax.set_yticks(y)
    ax.set_yticklabels(labels, fontsize=11, fontweight="bold", color=ESPRESSO)
    ax.set_xlim(0, 52)
    ax.set_xticks([])
    for s in ["top", "right", "bottom"]:
        ax.spines[s].set_visible(False)
    ax.spines["left"].set_color("#FFBA8A")
    ax.set_title("Distribusi Bobot ContextFusionScorer", fontsize=14, fontweight="bold", color=ORANGE, loc="left", pad=14)
    fig.text(0.05, 0.05, "Warna Pin Peta:   Hijau >= 75 (Sangat Cocok)   |   Kuning 50-74   |   Abu-abu < 50",
             fontsize=9.5, fontweight="bold", color=ORANGE_DEEP,
             bbox=dict(boxstyle="round,pad=0.45", facecolor="#FFF0E3", edgecolor=ORANGE, linewidth=1.6))
    plt.subplots_adjust(left=0.30, right=0.96, top=0.86, bottom=0.19)
    out_ch = os.path.join(OUT_DIR, "s9_fusion_chart.png")
    fig.savefig(out_ch, dpi=240)
    plt.close(fig)
    print("Built:", out_ch)


def build_slide10_stats_and_card():
    """Slide 10 left: 3 bold white stat tiles filling empty lower space + Right: Poppins QA scorecard."""
    # Left 3 stat tiles
    SW, SH = 790, 250
    st = Image.new("RGBA", (SW, SH), (0, 0, 0, 0))
    ds = ImageDraw.Draw(st)
    tiles = [
        ("11 / 11", "QA Gate PASS", EMERALD_RGB),
        ("9 ms", "Offline Fallback", ORANGE_RGB),
        ("0 Crash", "Emulator & Lint", ORANGE_DEEP_RGB),
    ]
    tw_box = 248
    gap = 23
    for i, (num, lbl, col) in enumerate(tiles):
        x = i * (tw_box + gap)
        ds.rounded_rectangle([x, 12, x + tw_box, SH - 12], radius=28, fill=WHITE_RGB)
        ds.rounded_rectangle([x + 16, SH - 76, x + tw_box - 16, SH - 28], radius=18, fill=col)
        fn = poppins(48, "ExtraBold")
        nw = ds.textlength(num, font=fn)
        ds.text((x + (tw_box - nw) / 2, 56), num, font=fn, fill=col)
        fl = poppins(20, "Bold")
        lw = ds.textlength(lbl, font=fl)
        ds.text((x + (tw_box - lw) / 2, SH - 66), lbl, font=fl, fill=WHITE_RGB)
    out_s = os.path.join(OUT_DIR, "s10_left_stats.png")
    st.save(out_s)
    print("Built:", out_s)

    # Right Poppins QA scorecard (rounded white container)
    W, H = 1320, 1080
    card = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dc = ImageDraw.Draw(card)
    dc.rounded_rectangle([6, 6, W - 6, H - 6], radius=36, fill=WHITE_RGB)
    dc.text((52, 42), "RELEASE GATE QA / QC SANTAP", font=poppins(36, "ExtraBold"), fill=ORANGE_RGB)
    dc.text((52, 98), "Commit terverifikasi: main @ b9219b6 (Siap Demo Kelas & Offline)", font=poppins(22, "Medium"), fill=MUTED_RGB)

    rows = [
        ("Automated QA Gate (run-santap-qa.ps1)", "11 / 11 PASS", EMERALD_RGB),
        ("Parity Kaggle Python vs Java 11", "10 / 10 (max 0.000005)", ORANGE_RGB),
        ("Evaluasi Live Gemini & Synthetic Suite", "100% (7/7 + 60 Uji)", ORANGE_DEEP_RGB),
        ("Audit Statis 43 File Java (Sensor & HTTPS)", "0 Pelanggaran", EMERALD_RGB),
        ("Latensi Pipeline Offline (Target < 300 ms)", "9 ms (33x Cepat)", ORANGE_RGB),
        ("Stabilitas Emulator & Ukuran APK Demo", "0 Crash | 8.74 MB", EMERALD_RGB),
    ]
    ry = 166
    for label, badge, col in rows:
        dc.rounded_rectangle([46, ry, W - 46, ry + 128], radius=24, fill=ORANGE_LIGHT_RGB, outline=ORANGE_BORDER_RGB, width=3)
        dc.text((76, ry + 45), label, font=poppins(25, "Bold"), fill=ESPRESSO_RGB)
        dc.rounded_rectangle([W - 418, ry + 26, W - 70, ry + 102], radius=28, fill=col)
        fb = poppins(24, "Bold")
        bw = dc.textlength(badge, font=fb)
        dc.text((W - 244 - bw / 2, ry + 46), badge, font=fb, fill=WHITE_RGB)
        ry += 146

    out_c = os.path.join(OUT_DIR, "s10_qa_card.png")
    card.save(out_c)
    print("Built:", out_c)


def build_slide11_dual_ux_v2():
    """Slide 11 showcase echoing Slide 4's vibrant alternating white/orange rhythm in REAL Poppins!"""
    W, H = 2240, 1120
    c = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(c)

    items = [
        ("LIGHT MODE (SENSOR)", "Otomatis > 80 Lux", "iphone_sensor.png", False),
        ("DARK MODE (LIVE AI)", "Otomatis < 10 Lux", "iphone_ai_voice.png", True),
        ("SHAKE-TO-SANTAP", "Acak Top-6 Instan", "iphone_shake.png", False),
        ("DETAIL & KOMPAS", "Pesan Apa + Bagikan", "iphone_detail.png", True),
    ]
    col_w = 530
    gap = 32
    x0 = (W - (4 * col_w + 3 * gap)) // 2
    for i, (title, sub, fname, is_orange) in enumerate(items):
        cx = x0 + i * (col_w + gap)
        bg = ORANGE_RGB if is_orange else ORANGE_LIGHT_RGB
        outl = ORANGE_DEEP_RGB if is_orange else ORANGE_BORDER_RGB
        d.rounded_rectangle([cx, 12, cx + col_w, H - 12], radius=34, fill=bg, outline=outl, width=4)

        pill_bg = WHITE_RGB if is_orange else ORANGE_RGB
        pill_fg = ORANGE_RGB if is_orange else WHITE_RGB
        d.rounded_rectangle([cx + 36, 36, cx + col_w - 36, 102], radius=30, fill=pill_bg)
        ft = poppins(27, "ExtraBold")
        tw = d.textlength(title, font=ft)
        d.text((cx + (col_w - tw) / 2, 50), title, font=ft, fill=pill_fg)

        im = Image.open(os.path.join(PPT_ASSETS, fname)).convert("RGBA")
        ph = 865
        pw = int(ph * im.width / im.height)
        c.alpha_composite(im.resize((pw, ph), Image.LANCZOS), (cx + (col_w - pw) // 2, 124))

        sub_col = WHITE_RGB if is_orange else ORANGE_DEEP_RGB
        fs = poppins(25, "Bold")
        sw = d.textlength(sub, font=fs)
        d.text((cx + (col_w - sw) / 2, H - 84), sub, font=fs, fill=sub_col)

    out = os.path.join(OUT_DIR, "s11_dual_ux_v2.png")
    c.save(out)
    print("Built:", out)


def build_slide12_timeline_and_banner():
    """Slide 12 left: Slide-2-style 4-step vertical orange numbered timeline + top-right banner + chapter strip."""
    # Left 4-step timeline (fills y=290..960 cleanly)
    W, H = 810, 680
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([38, 42, 48, 570], fill=ORANGE_RGB)

    steps = [
        ("1", "Splash & Auto-Init  |  Faqih", "Buka aplikasi SANTAP: GPS & cuaca Open-Meteo langsung aktif otomatis di onResume()."),
        ("2", "AI Mood & Shake  |  Rayhan", "Input suara/emoji ke Gemini 3.5 Flash lalu kocok HP untuk acak ulang rekomendasi Top-6."),
        ("3", "4 Sensor Real-Time  |  Ni'mah", "Tutup sensor cahaya (Auto Dark Mode) dan verifikasi akurasi Lux, GPS, Accel, & Kompas."),
        ("4", "Peta Dual-Mode & Favorit  |  Faqih", "Filter 36 POI Surabaya, cek ETA Jalan/Motor, putar HP untuk kompas 360° & Mood Insight."),
    ]
    sy = 10
    for num, head, desc in steps:
        d.ellipse([12, sy, 74, sy + 62], fill=ORANGE_RGB)
        fn = poppins(32, "ExtraBold")
        nw = d.textlength(num, font=fn)
        d.text((43 - nw / 2, sy + 11), num, font=fn, fill=WHITE_RGB)
        d.text((96, sy + 4), head, font=poppins(25, "Bold"), fill=ORANGE_RGB)
        draw_wrapped(d, desc, 96, sy + 44, W - 110, poppins(20, "Regular"), ESPRESSO_RGB, 1.28)
        sy += 170
    out_tl = os.path.join(OUT_DIR, "s12_demo_timeline.png")
    im.save(out_tl)
    print("Built:", out_tl)

    # Top-right banner white text for chamfered orange block
    BW, BH = 780, 120
    bn = Image.new("RGBA", (BW, BH), (0, 0, 0, 0))
    db = ImageDraw.Draw(bn)
    db.text((24, 14), "VIDEO DEMO PRODUK SANTAP", font=poppins(34, "ExtraBold"), fill=WHITE_RGB)
    db.text((24, 66), "Full HD 1080p  |  Durasi 26 Detik  |  HyperFrames + GSAP", font=poppins(22, "SemiBold"), fill=(255, 232, 205, 255))
    out_bn = os.path.join(OUT_DIR, "s12_video_banner.png")
    bn.save(out_bn)
    print("Built:", out_bn)

    # Bottom 5-chapter progress pills below video (fits x=905..1695 cleanly)
    CW, CH = 940, 74
    ch = Image.new("RGBA", (CW, CH), (0, 0, 0, 0))
    dc = ImageDraw.Draw(ch)
    chaps = [("00s Hook", ORANGE_RGB), ("05s Live AI", ORANGE_DEEP_RGB), ("10s 4 Sensor", EMERALD_RGB), ("16s Peta 36 POI", ORANGE_RGB), ("21s QA Gate", ESPRESSO_RGB)]
    pw = 178
    gap = 12
    for i, (txt, col) in enumerate(chaps):
        x = i * (pw + gap)
        dc.rounded_rectangle([x, 8, x + pw, CH - 8], radius=24, fill=col)
        ft = poppins(19, "Bold")
        tw = dc.textlength(txt, font=ft)
        dc.text((x + (pw - tw) / 2, 23), txt, font=ft, fill=WHITE_RGB)
    out_ch = os.path.join(OUT_DIR, "s12_chapters.png")
    ch.save(out_ch)
    print("Built:", out_ch)


def build_slide13_team_cards():
    """Slide 13 middle-left: 3 Crisp White Team Cards matching Slide 1 NRPs and Slide 3 card aesthetics."""
    W, H = 940, 225
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    members = [
        ("Rayhan Agnan K.", "5027241102", "Fitur 1 : Hybrid AI\n& Evaluasi QA"),
        ("Ni'mah Fauziyyah", "5027241103", "Fitur 3 : 4 Sensor\n& Atmosfer Live"),
        ("M. Faqih R.", "5027241123", "Lead : UI/UX, Peta,\nFavorit & Profil"),
    ]
    cw = 298
    gap = 23
    for i, (name, nrp, role) in enumerate(members):
        x = i * (cw + gap)
        d.rounded_rectangle([x, 6, x + cw, H - 6], radius=26, fill=WHITE_RGB)
        d.rounded_rectangle([x + 18, 22, x + cw - 18, 66], radius=18, fill=ORANGE_RGB)
        fn = poppins(21, "Bold")
        nw = d.textlength(nrp, font=fn)
        d.text((x + (cw - nw) / 2, 30), nrp, font=fn, fill=WHITE_RGB)

        fm = poppins(23, "ExtraBold")
        mw = d.textlength(name, font=fm)
        d.text((x + (cw - mw) / 2, 82), name, font=fm, fill=ESPRESSO_RGB)

        ry = 128
        for ln in role.split("\n"):
            fr = poppins(19, "Medium")
            rw = d.textlength(ln, font=fr)
            d.text((x + (cw - rw) / 2, ry), ln, font=fr, fill=MUTED_RGB)
            ry += 30
    out = os.path.join(OUT_DIR, "s13_team_cards.png")
    im.save(out)
    print("Built:", out)


if __name__ == "__main__":
    build_slide5_left_timeline()
    build_slide5_right_visual()
    build_slide6_lux_and_compass()
    build_slide7_3tier_bento()
    build_slide8_kpi_and_cm()
    build_slide9_eq_and_chart()
    build_slide10_stats_and_card()
    build_slide11_dual_ux_v2()
    build_slide12_timeline_and_banner()
    build_slide13_team_cards()
    print("ALL V2 CANVA POPPINS ASSETS BUILT.")
