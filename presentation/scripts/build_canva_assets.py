"""
Build vibrant SANTAP Orange (#FF6B00) + White visual charts and iPhone composites
matching the exact visual language of Canva presentation DAHdKArYb68 (PITCHING SANTAP).
"""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch

WORKSPACE = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
PPT_ASSETS = os.path.join(WORKSPACE, "presentation", "assets")
OUT_DIR = os.path.join(WORKSPACE, "presentation", "canva_assets")
os.makedirs(OUT_DIR, exist_ok=True)

# Exact Canva Deck Palette (sampled from Slides 1-4 of DAHdKArYb68)
ORANGE_MAIN = "#FF6600"
ORANGE_DEEP = "#E65100"
ORANGE_LIGHT = "#FFF3E8"
ORANGE_MID = "#FF944D"
EMERALD = "#1F7A63"
CHARCOAL = "#222222"
MUTED = "#5A5A5A"
BORDER = "#FFD4B2"


def get_font(size, bold=False):
    for p in [
        r"C:\Windows\Fonts\segoeuib.ttf" if bold else r"C:\Windows\Fonts\segoeui.ttf",
        r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\arial.ttf",
    ]:
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def build_slide5_gps_shake():
    """Slide 5 right visual: Shake waveform in Canva Orange + Shake iPhone mockup."""
    plt.rcParams["font.family"] = "DejaVu Sans"
    fig, ax = plt.subplots(figsize=(6.4, 3.2), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")
    ax.set_facecolor("#FFF9F4")
    t = np.linspace(0, 3.0, 400)
    sig = 0.8 + 0.35 * np.sin(8 * t) + 0.15 * np.cos(17 * t)
    sig += 14.5 * np.exp(-((t - 0.85) / 0.08) ** 2)
    sig += 13.8 * np.exp(-((t - 1.28) / 0.09) ** 2)
    sig += 12.6 * np.exp(-((t - 1.75) / 0.08) ** 2)

    ax.axvspan(1.28, 2.28, color="#FFE0CC", alpha=0.75, label="Debounce 1000 ms")
    ax.axhline(12.0, color=ORANGE_DEEP, linestyle="--", linewidth=1.8, label="Threshold Δg > 12.0 m/s²")
    ax.plot(t, sig, color=ORANGE_MAIN, linewidth=2.4)
    ax.scatter([0.85, 1.28], [15.4, 14.6], color=EMERALD, s=60, zorder=5)
    ax.annotate("Peak 1", xy=(0.85, 15.5), xytext=(0.40, 16.7), fontsize=8.5, fontweight="bold", color=EMERALD)
    ax.annotate("Peak 2 -> Trigger!", xy=(1.28, 14.7), xytext=(1.38, 16.5), fontsize=8.5, fontweight="bold", color=ORANGE_DEEP,
                arrowprops=dict(arrowstyle="->", color=ORANGE_DEEP, lw=1.2))
    ax.set_ylim(0, 19.0)
    ax.set_xlim(0, 3.0)
    ax.set_xlabel("Waktu (detik)", fontsize=8.5, fontweight="bold", color=CHARCOAL)
    ax.set_ylabel("Δg (m/s²)", fontsize=8.5, fontweight="bold", color=CHARCOAL)
    ax.set_title("Low-Pass Gravity Filter (ShakeDetector.java)", fontsize=10, fontweight="bold", color=ORANGE_MAIN, loc="left")
    ax.legend(loc="lower right", fontsize=7.5, frameon=True, facecolor="#FFFFFF")
    ax.grid(True, linestyle=":", alpha=0.45, color="#FFB07A")
    for s in ["top", "right"]:
        ax.spines[s].set_visible(False)
    plt.tight_layout()
    wf_tmp = os.path.join(OUT_DIR, "_tmp_wf.png")
    fig.savefig(wf_tmp, dpi=240)
    plt.close(fig)

    # Compose side-by-side: Shake iPhone + Waveform + Map ETA card
    W, H = 1400, 1280
    canvas = Image.new("RGBA", (W, H), (255, 255, 255, 0))
    d = ImageDraw.Draw(canvas)

    wf = Image.open(wf_tmp).convert("RGBA").resize((840, 420), Image.LANCZOS)
    d.rounded_rectangle([10, 40, 870, 490], radius=28, fill=(255, 255, 255, 255), outline=(255, 150, 80, 255), width=4)
    canvas.alpha_composite(wf, (20, 55))

    # Bottom-left mini card for GPS OSMDroid + Dual-Mode ETA
    d.rounded_rectangle([10, 530, 870, 1220], radius=28, fill=(255, 245, 236, 255), outline=(255, 102, 0, 255), width=4)
    d.rounded_rectangle([38, 560, 490, 622], radius=24, fill=(255, 102, 0, 255))
    d.text((62, 574), "GPS + PETA OSMDROID", font=get_font(28, True), fill=(255, 255, 255, 255))

    bullets = [
        ("36 POI Surabaya Terkalibrasi", "Room DB lokal + filter radius 500m - 3km"),
        ("Dual-Mode ETA (OSRM)", "Bandingkan rute Jalan Kaki vs Motor + tips hujan"),
        ("Pin Skor AI Dinamis", "Hijau >=75  |  Kuning 50-74  |  Abu-abu <50"),
        ("Fallback Dalam Ruangan", "Otomatis ke koordinat ITS Surabaya jika GPS lemah"),
    ]
    by = 658
    for title, desc in bullets:
        d.ellipse([44, by + 10, 62, by + 28], fill=(255, 102, 0, 255))
        d.text((80, by), title, font=get_font(28, True), fill=(34, 34, 34, 255))
        d.text((80, by + 38), desc, font=get_font(23, False), fill=(90, 90, 90, 255))
        by += 135

    # Right tall iPhone Shake mockup
    p_shake = Image.open(os.path.join(PPT_ASSETS, "iphone_shake.png")).convert("RGBA")
    ph = 1220
    pw = int(ph * p_shake.width / p_shake.height)
    p_shake = p_shake.resize((pw, ph), Image.LANCZOS)
    canvas.alpha_composite(p_shake, (W - pw + 20, 30))

    out = os.path.join(OUT_DIR, "canva_slide5_gps_shake.png")
    canvas.save(out)
    os.remove(wf_tmp)
    print("Built:", out)


def build_slide6_lux_bar():
    """Slide 6 left bottom visual: 4-zone Lux Hysteresis bar in Canva Orange palette."""
    plt.rcParams["font.family"] = "DejaVu Sans"
    fig, ax = plt.subplots(figsize=(7.6, 2.3), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")
    ax.axis("off")
    ax.set_xlim(0, 12)
    ax.set_ylim(0, 3.6)

    zones = [
        (0.10, 0.25, 2.80, 3.05, "< 10 Lux", "DARK MODE", "Otomatis redup +\nboost kuliner malam", "#262626", "#FFFFFF", "#FF8533"),
        (3.10, 0.25, 2.80, 3.05, "10 - 80 Lux", "DEADBAND", "Pertahankan tema\n(anti-flicker UI)", "#FFF3E8", "#333333", "#FF6600"),
        (6.10, 0.25, 2.80, 3.05, "> 80 Lux", "LIGHT MODE", "Tema terang +\nkonteks siang normal", "#FFE4CC", "#7A2E00", "#FF6600"),
        (9.10, 0.25, 2.80, 3.05, "> 1000 Lux", "SIANG TERIK", "Boost indoor AC &\nminuman segar", "#FF6600", "#FFFFFF", "#CC4400"),
    ]
    for zx, zy, zw, zh, rng, title, desc, bg, fg, accent in zones:
        b = FancyBboxPatch((zx, zy), zw, zh, boxstyle="round,pad=0.05,rounding_size=0.22",
                           facecolor=bg, edgecolor=accent, linewidth=2.2)
        ax.add_patch(b)
        ax.text(zx + zw / 2, zy + zh - 0.55, rng, ha="center", fontsize=11.5, fontweight="bold", color="#FFD6B0" if bg == "#FF6600" else accent)
        ax.text(zx + zw / 2, zy + zh - 1.18, title, ha="center", fontsize=10, fontweight="bold", color=fg)
        ax.text(zx + zw / 2, zy + 0.72, desc, ha="center", va="center", fontsize=8.3, color=fg)
    plt.subplots_adjust(left=0, right=1, top=1, bottom=0)
    out = os.path.join(OUT_DIR, "canva_slide6_lux_bar.png")
    fig.savefig(out, dpi=240)
    plt.close(fig)
    print("Built:", out)


def build_slide8_kaggle_cm():
    """Slide 8 right visual: 3-Tier Hybrid AI + Real Kaggle Confusion Matrix in Canva Orange."""
    cm_path = os.path.join(WORKSPACE, "kaggle", "outputs", "confusion_matrix_emotion.png")
    plt.rcParams["font.family"] = "DejaVu Sans"
    fig = plt.figure(figsize=(7.6, 6.2), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")

    ax_top = fig.add_axes([0.02, 0.65, 0.96, 0.33])
    ax_top.axis("off")
    ax_top.set_xlim(0, 12)
    ax_top.set_ylim(0, 3.5)
    ax_top.text(0.1, 3.05, "Pipeline 3-Tier Hybrid AI SANTAP (Zero Single Point of Failure)", fontsize=10.5, fontweight="bold", color=ORANGE_MAIN)

    tiers = [
        (0.1, 0.25, 3.55, 2.45, "TIER 0 · INSTAN", "OfflineMoodLexicon", "< 3 ms | 0 API\nNegation-aware ID", EMERALD),
        (4.2, 0.25, 3.55, 2.45, "TIER 1 · ON-DEVICE", "Kaggle TF-IDF + LogReg", "1.47 ms | 152.6 KB\nMacro-F1 85.15%", ORANGE_MAIN),
        (8.3, 0.25, 3.55, 2.45, "TIER 2 · CLOUD AI", "Live Gemini 3.5 Flash", "6 Alasan Unik + Voice\nID-Grounding Guard", "#CC4400"),
    ]
    for tx, ty, tw, th, head, name, desc, col in tiers:
        box = FancyBboxPatch((tx, ty), tw, th, boxstyle="round,pad=0.05,rounding_size=0.22",
                             facecolor="#FFF9F4", edgecolor=col, linewidth=2.0)
        ax_top.add_patch(box)
        hdr = FancyBboxPatch((tx, ty + th - 0.60), tw, 0.60, boxstyle="round,pad=0.05,rounding_size=0.18",
                             facecolor=col, edgecolor="none")
        ax_top.add_patch(hdr)
        ax_top.text(tx + tw / 2, ty + th - 0.30, head, ha="center", va="center", fontsize=8.0, fontweight="bold", color="#FFFFFF")
        ax_top.text(tx + tw / 2, ty + 1.25, name, ha="center", va="center", fontsize=8.8, fontweight="bold", color=CHARCOAL)
        ax_top.text(tx + tw / 2, ty + 0.52, desc, ha="center", va="center", fontsize=7.6, color=MUTED)
    for ax_x in [3.78, 7.88]:
        ax_top.annotate("", xy=(ax_x + 0.36, 1.45), xytext=(ax_x, 1.45),
                        arrowprops=dict(arrowstyle="->", color=ORANGE_MAIN, lw=2.2))

    ax_bot = fig.add_axes([0.05, 0.02, 0.90, 0.60])
    ax_bot.axis("off")
    if os.path.exists(cm_path):
        ax_bot.imshow(Image.open(cm_path))
    out = os.path.join(OUT_DIR, "canva_slide8_kaggle_cm.png")
    fig.savefig(out, dpi=240)
    plt.close(fig)
    print("Built:", out)


def build_slide9_fusion():
    """Slide 9 right visual: ContextFusionScorer 40/25/20/15 in Canva Orange."""
    plt.rcParams["font.family"] = "DejaVu Sans"
    fig, ax = plt.subplots(figsize=(7.2, 4.4), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")
    ax.set_facecolor("#FFF9F4")
    labels = ["Mood & AI\n(S_mood)", "Cuaca Real-Time\n(S_cuaca)", "Jarak Haversine\n(S_jarak)", "Cahaya & Waktu\n(S_siang_malam)"]
    vals = [40, 25, 20, 15]
    cols = [ORANGE_MAIN, "#FF8C33", EMERALD, "#FFB84D"]
    y = np.arange(len(labels))[::-1]
    bars = ax.barh(y, vals, height=0.56, color=cols, edgecolor="none", zorder=3)
    for bar, v in zip(bars, vals):
        ax.text(v + 1.4, bar.get_y() + bar.get_height() / 2, f"{v}%", va="center", ha="left",
                fontsize=13, fontweight="bold", color=CHARCOAL)
    ax.set_yticks(y)
    ax.set_yticklabels(labels, fontsize=10.5, fontweight="bold", color=CHARCOAL)
    ax.set_xlim(0, 52)
    ax.set_xticks([])
    for s in ["top", "right", "bottom"]:
        ax.spines[s].set_visible(False)
    ax.spines["left"].set_color("#FFBA8A")
    ax.set_title("Bobot ContextFusionScorer (Skor 0 - 100)", fontsize=13, fontweight="bold", color=ORANGE_MAIN, loc="left", pad=14)
    fig.text(0.05, 0.05, "Kode Warna Pin Peta:   ● Hijau >= 75 (Sangat Cocok)    ● Kuning 50-74    ● Abu-abu < 50",
             fontsize=9.2, fontweight="bold", color=ORANGE_DEEP,
             bbox=dict(boxstyle="round,pad=0.45", facecolor="#FFF0E3", edgecolor=ORANGE_MAIN, linewidth=1.4))
    plt.subplots_adjust(left=0.30, right=0.96, top=0.85, bottom=0.20)
    out = os.path.join(OUT_DIR, "canva_slide9_fusion.png")
    fig.savefig(out, dpi=240)
    plt.close(fig)
    print("Built:", out)


def build_slide10_qa_card():
    """Slide 10 right visual: Crisp white scorecard popping on Canva Orange background."""
    plt.rcParams["font.family"] = "DejaVu Sans"
    fig, ax = plt.subplots(figsize=(6.8, 5.2), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")
    ax.axis("off")
    ax.set_xlim(0, 10)
    ax.set_ylim(0, 8.2)
    ax.text(0.4, 7.55, "HASIL QA / QC & BENCHMARK SANTAP", fontsize=12.5, fontweight="bold", color=ORANGE_MAIN)
    ax.text(0.4, 7.05, "Commit terverifikasi: main @ b9219b6 (Siap Demo Offline)", fontsize=8.8, color=MUTED)

    rows = [
        ("Automated QA Gate (run-santap-qa.ps1)", "11 / 11 PASS", EMERALD),
        ("Parity Kaggle Python vs Java 11", "10 / 10 (Δ 0.000005)", ORANGE_MAIN),
        ("Evaluasi Live Gemini & Synthetic Suite", "100% (7/7 + 60 uji)", ORANGE_DEEP),
        ("Audit Statis 43 File Java (Sensor & HTTPS)", "0 Pelanggaran", EMERALD),
        ("Latensi Pipeline Offline (Target < 300 ms)", "9 ms (33x cepat)", ORANGE_MAIN),
        ("Stabilitas Emulator & Ukuran APK Demo", "0 Crash | 8.74 MB", EMERALD),
    ]
    for i, (label, badge, col) in enumerate(rows):
        ry = 5.85 - i * 1.05
        bg = FancyBboxPatch((0.35, ry), 9.30, 0.82, boxstyle="round,pad=0.04,rounding_size=0.18",
                            facecolor="#FFF9F4", edgecolor="#FFD4B2", linewidth=1.3)
        ax.add_patch(bg)
        ax.text(0.62, ry + 0.41, label, va="center", fontsize=8.8, fontweight="bold", color=CHARCOAL)
        pill = FancyBboxPatch((6.60, ry + 0.14), 2.85, 0.54, boxstyle="round,pad=0.02,rounding_size=0.22",
                              facecolor=col, edgecolor="none")
        ax.add_patch(pill)
        ax.text(8.02, ry + 0.41, badge, va="center", ha="center", fontsize=8.4, fontweight="bold", color="#FFFFFF")
    plt.subplots_adjust(left=0, right=1, top=1, bottom=0)
    out = os.path.join(OUT_DIR, "canva_slide10_qa_card.png")
    fig.savefig(out, dpi=240)
    plt.close(fig)
    print("Built:", out)


def build_slide11_dual_ux():
    """Slide 11 showcase: Light Mode Sensor + Dark Mode Detail + Shake Sheet + Auto-Theme badge."""
    W, H = 2200, 1080
    canvas = Image.new("RGBA", (W, H), (255, 255, 255, 0))
    d = ImageDraw.Draw(canvas)

    phones = [
        ("LIGHT MODE (SENSOR)", "Otomatis > 80 Lux", "iphone_sensor.png", 90),
        ("DARK MODE (LIVE AI)", "Otomatis < 10 Lux", "iphone_ai_voice.png", 630),
        ("SHAKE-TO-SANTAP", "Acak Top-6 Instan", "iphone_shake.png", 1170),
        ("DETAIL & KOMPAS", "Pesan Apa + Bagikan", "iphone_detail.png", 1710),
    ]
    pw = 415
    for title, sub, fname, px in phones:
        im = Image.open(os.path.join(PPT_ASSETS, fname)).convert("RGBA")
        ph = int(pw * im.height / im.width)
        im = im.resize((pw, ph), Image.LANCZOS)
        # Pill header in Canva Orange
        d.rounded_rectangle([px + 12, 18, px + pw - 12, 82], radius=30, fill=(255, 102, 0, 255))
        ft = get_font(26, True)
        wt = d.textlength(title, font=ft)
        d.text((px + (pw - wt) / 2, 34), title, font=ft, fill=(255, 255, 255, 255))
        canvas.alpha_composite(im, (px, 105))
        fs = get_font(24, True)
        ws = d.textlength(sub, font=fs)
        d.text((px + (pw - ws) / 2, 105 + ph + 16), sub, font=fs, fill=(230, 81, 0, 255))

    out = os.path.join(OUT_DIR, "canva_slide11_dual_ux.png")
    canvas.save(out)
    print("Built:", out)


if __name__ == "__main__":
    build_slide5_gps_shake()
    build_slide6_lux_bar()
    build_slide8_kaggle_cm()
    build_slide9_fusion()
    build_slide10_qa_card()
    build_slide11_dual_ux()
    print("ALL CANVA-THEMED ASSETS GENERATED.")
