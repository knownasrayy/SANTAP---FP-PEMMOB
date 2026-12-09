"""
Build crisp iPhone 16 Pro titanium mockups from real SANTAP Android captures
and high-DPI technical infographics for the ITS Mobile 2026 PPTX deck and HyperFrames demo video.
"""
import os
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch, Circle, Wedge, FancyArrowPatch

WORKSPACE = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ART_UI = r"C:\Users\rayha\.gemini\antigravity\brain\de562174-d97e-4e89-aede-83d0fa82a254\ui_showcase"
OUT_DIR = os.path.join(WORKSPACE, "presentation", "assets")
os.makedirs(OUT_DIR, exist_ok=True)

# Brand palette harmonizing ITS Mobile 2026 + SANTAP
ITS_NAVY = "#0E2841"
ITS_BLUE = "#005AA7"
ITS_CYAN = "#0F9ED5"
ITS_GOLD = "#F6C800"
SANTAP_ORANGE = "#D95D39"
SANTAP_GREEN = "#1F7A63"
BG_LIGHT = "#F7F9FC"
TEXT_DARK = "#122033"
TEXT_MUTED = "#5A6B7F"


def get_font(size, bold=False):
    candidates = [
        r"C:\Windows\Fonts\segoeuib.ttf" if bold else r"C:\Windows\Fonts\segoeui.ttf",
        r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\arial.ttf",
    ]
    for c in candidates:
        if os.path.exists(c):
            return ImageFont.truetype(c, size)
    return ImageFont.load_default()


def rounded_mask(size, radius):
    w, h = size
    scale = 4
    m = Image.new("L", (w * scale, h * scale), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([0, 0, w * scale - 1, h * scale - 1], radius=radius * scale, fill=255)
    return m.resize((w, h), Image.LANCZOS)


def make_iphone_mockup(src_path, out_path, is_light_top=False, target_h=1680):
    """
    Render a sleek iPhone 16 Pro Natural Titanium mockup around a real SANTAP screenshot.
    Crops Android status/nav chrome cleanly and draws a clean iOS Dynamic Island top bar.
    """
    raw = Image.open(src_path).convert("RGBA")
    rw, rh = raw.size
    # Crop Android top status bar (~76px on 2400px tall) and tiny bottom gesture bar (~34px)
    crop_top = int(rh * 0.032)
    crop_bot = int(rh * 0.015)
    cropped = raw.crop((0, crop_top, rw, rh - crop_bot))

    # Screen dimensions inside iPhone frame (19.5:9ish)
    scr_h = int(target_h * 0.905)
    scr_w = int(scr_h * 0.462)
    ios_bar_h = int(scr_h * 0.044)
    app_h = scr_h - ios_bar_h

    # Sample top background color of cropped app so iOS status bar blends seamlessly
    top_strip = cropped.crop((40, 2, cropped.width - 40, 14)).resize((1, 1), Image.BILINEAR)
    top_bg = top_strip.getpixel((0, 0))[:3]
    lum = 0.299 * top_bg[0] + 0.587 * top_bg[1] + 0.114 * top_bg[2]
    fg_dark = lum > 155

    # Compose screen image
    screen = Image.new("RGBA", (scr_w, scr_h), top_bg + (255,))
    app_resized = cropped.resize((scr_w, app_h), Image.LANCZOS)
    screen.paste(app_resized, (0, ios_bar_h))

    # Draw crisp iOS status bar (9:41 + Dynamic Island + signal/battery)
    sd = ImageDraw.Draw(screen)
    fg = (22, 26, 32, 255) if fg_dark else (245, 247, 250, 255)
    f_time = get_font(int(ios_bar_h * 0.44), bold=True)
    sd.text((int(scr_w * 0.085), int(ios_bar_h * 0.28)), "9:41", font=f_time, fill=fg)

    # Dynamic Island pill
    di_w = int(scr_w * 0.28)
    di_h = int(ios_bar_h * 0.54)
    di_x = (scr_w - di_w) // 2
    di_y = int(ios_bar_h * 0.23)
    sd.rounded_rectangle([di_x, di_y, di_x + di_w, di_y + di_h], radius=di_h // 2, fill=(10, 11, 14, 255))
    # Subtle front camera lens dot inside Dynamic Island
    cam_r = max(4, int(di_h * 0.19))
    cam_cx = di_x + di_w - int(di_h * 0.55)
    cam_cy = di_y + di_h // 2
    sd.ellipse([cam_cx - cam_r, cam_cy - cam_r, cam_cx + cam_r, cam_cy + cam_r], fill=(24, 34, 52, 255))
    sd.ellipse([cam_cx - cam_r // 2, cam_cy - cam_r // 2, cam_cx + cam_r // 2, cam_cy + cam_r // 2], fill=(55, 88, 130, 220))

    # Signal bars & battery icon on right
    bx = int(scr_w * 0.84)
    by = int(ios_bar_h * 0.36)
    bw = int(scr_w * 0.068)
    bh = int(ios_bar_h * 0.32)
    sd.rounded_rectangle([bx, by, bx + bw, by + bh], radius=4, outline=fg, width=2)
    sd.rounded_rectangle([bx + 3, by + 3, bx + bw - 4, by + bh - 3], radius=2, fill=fg)
    sd.rectangle([bx + bw + 2, by + bh // 3, bx + bw + 5, by + 2 * bh // 3], fill=fg)
    # 4 signal bars
    sx0 = bx - int(scr_w * 0.075)
    for k in range(4):
        sh = int(bh * (0.4 + 0.2 * k))
        sd.rounded_rectangle([sx0 + k * 9, by + bh - sh, sx0 + k * 9 + 5, by + bh], radius=2, fill=fg)

    # Bottom home indicator bar
    hi_w = int(scr_w * 0.34)
    hi_h = max(5, int(scr_h * 0.0045))
    hi_x = (scr_w - hi_w) // 2
    hi_y = scr_h - int(scr_h * 0.012)
    hi_col = (255, 255, 255, 165) if not fg_dark else (30, 34, 42, 140)
    sd.rounded_rectangle([hi_x, hi_y, hi_x + hi_w, hi_y + hi_h], radius=hi_h // 2, fill=hi_col)

    # Frame geometry
    bezel = int(scr_w * 0.036)
    rim = int(scr_w * 0.014)
    frame_w = scr_w + 2 * (bezel + rim)
    frame_h = scr_h + 2 * (bezel + rim)
    pad_x = int(frame_w * 0.10)
    pad_y = int(frame_h * 0.05)
    canvas_w = frame_w + 2 * pad_x
    canvas_h = frame_h + 2 * pad_y

    canvas = Image.new("RGBA", (canvas_w, canvas_h), (0, 0, 0, 0))
    fx, fy = pad_x, pad_y

    # Soft studio drop shadow
    shadow = Image.new("RGBA", (canvas_w, canvas_h), (0, 0, 0, 0))
    shd = ImageDraw.Draw(shadow)
    outer_r = int(scr_w * 0.145)
    shd.rounded_rectangle([fx + 6, fy + 18, fx + frame_w + 6, fy + frame_h + 18], radius=outer_r, fill=(8, 16, 30, 115))
    shadow = shadow.filter(ImageFilter.GaussianBlur(radius=24))
    canvas = Image.alpha_composite(canvas, shadow)

    # Side hardware buttons (left volume/action, right power)
    bd = ImageDraw.Draw(canvas)
    btn_col = (88, 95, 108, 255)
    bd.rounded_rectangle([fx - 5, fy + int(frame_h * 0.17), fx + 3, fy + int(frame_h * 0.21)], radius=3, fill=btn_col)
    bd.rounded_rectangle([fx - 5, fy + int(frame_h * 0.24), fx + 3, fy + int(frame_h * 0.31)], radius=3, fill=btn_col)
    bd.rounded_rectangle([fx - 5, fy + int(frame_h * 0.33), fx + 3, fy + int(frame_h * 0.40)], radius=3, fill=btn_col)
    bd.rounded_rectangle([fx + frame_w - 3, fy + int(frame_h * 0.27), fx + frame_w + 5, fy + int(frame_h * 0.37)], radius=3, fill=btn_col)

    # Outer Titanium shell
    bd.rounded_rectangle([fx, fy, fx + frame_w, fy + frame_h], radius=outer_r, fill=(44, 48, 56, 255), outline=(142, 148, 160, 255), width=max(3, rim // 2))
    # Inner obsidian glass bezel
    ix, iy = fx + rim, fy + rim
    iw, ih = frame_w - 2 * rim, frame_h - 2 * rim
    inner_r = int(outer_r * 0.90)
    bd.rounded_rectangle([ix, iy, ix + iw, iy + ih], radius=inner_r, fill=(10, 11, 14, 255))

    # Paste rounded screen
    sx, sy = ix + bezel, iy + bezel
    scr_r = int(inner_r * 0.86)
    mask = rounded_mask((scr_w, scr_h), scr_r)
    canvas.paste(screen, (sx, sy), mask)

    # Crisp subtle edge specular highlight on outer bezel
    spec = Image.new("RGBA", (canvas_w, canvas_h), (0, 0, 0, 0))
    spd = ImageDraw.Draw(spec)
    spd.rounded_rectangle([fx + 2, fy + 2, fx + frame_w - 2, fy + frame_h - 2], radius=outer_r, outline=(255, 255, 255, 55), width=2)
    canvas = Image.alpha_composite(canvas, spec)

    canvas.save(out_path)
    return canvas


def build_all_iphones():
    screens = {
        "splash": os.path.join(ART_UI, "live_logo", "logo_01b_splash_screen.png"),
        "ai_voice": os.path.join(ART_UI, "live_v5", "live_v5_01_tab_ai_voice_live.png"),
        "ai_cards": os.path.join(ART_UI, "live_gemini", "live_gemini_v3_02_cards.png"),
        "shake": os.path.join(ART_UI, "live_v3", "live_v3_03_shake_photo_sheet.png"),
        "map_dual": os.path.join(ART_UI, "live_v5", "live_v5_03_map_dual_mode.png"),
        "detail": os.path.join(ART_UI, "live_v5", "live_v5_02_detail_top_menu_share.png"),
        "sensor": os.path.join(ART_UI, "live_v3", "live_v3_08_sensor_sky.png"),
        "favorit": os.path.join(ART_UI, "live_v5", "live_v5_04_favorit_insight.png"),
        "taste": os.path.join(ART_UI, "live_v5", "live_v5_05_tab_ai_taste_learned.png"),
    }
    imgs = {}
    for name, path in screens.items():
        out = os.path.join(OUT_DIR, f"iphone_{name}.png")
        imgs[name] = make_iphone_mockup(path, out)
        print(f"Built {out} ({imgs[name].size})")

    # Hero 3-phone fanned composite for Cover & Demo Fungsi
    cw, ch = 2200, 1780
    hero = Image.new("RGBA", (cw, ch), (0, 0, 0, 0))
    left_p = imgs["map_dual"].resize((690, int(690 * imgs["map_dual"].height / imgs["map_dual"].width)), Image.LANCZOS).rotate(8, expand=True, resample=Image.BICUBIC)
    right_p = imgs["detail"].resize((690, int(690 * imgs["detail"].height / imgs["detail"].width)), Image.LANCZOS).rotate(-8, expand=True, resample=Image.BICUBIC)
    center_p = imgs["ai_voice"].resize((790, int(790 * imgs["ai_voice"].height / imgs["ai_voice"].width)), Image.LANCZOS)

    hero.alpha_composite(left_p, (140, 175))
    hero.alpha_composite(right_p, (cw - right_p.width - 140, 175))
    hero.alpha_composite(center_p, ((cw - center_p.width) // 2, 45))
    hero_path = os.path.join(OUT_DIR, "hero_3phones_cover.png")
    hero.save(hero_path)
    print("Built:", hero_path)

    # 5-phone end-to-end UI/UX Prototype Flow composite (Slide 12)
    fw, fh = 3600, 1520
    flow = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    fd = ImageDraw.Draw(flow)
    f_step = get_font(34, bold=True)
    f_sub = get_font(25, bold=False)

    items = [
        ("01", "Splash & Auto-Init", "Sensor & cuaca siap otomatis", imgs["splash"]),
        ("02", "Tab AI Live + Voice", "Gemini 3.5 Flash & 5 Mood", imgs["ai_voice"]),
        ("03", "Peta Dual-Mode", "36 POI & ETA Jalan/Motor", imgs["map_dual"]),
        ("04", "Detail & Kompas", "Pesan Apa & Rute Arah 360", imgs["detail"]),
        ("05", "Favorit & Insight", "Pola mood & tag suasana", imgs["favorit"]),
    ]
    pw = 585
    gap = 120
    total_w = len(items) * pw + (len(items) - 1) * gap
    x0 = (fw - total_w) // 2
    for idx, (num, title, sub, im) in enumerate(items):
        ph = int(pw * im.height / im.width)
        rim = im.resize((pw, ph), Image.LANCZOS)
        px = x0 + idx * (pw + gap)
        py = 135
        flow.alpha_composite(rim, (px, py))

        # Top badge pill
        pill_w = 430
        pill_x = px + (pw - pill_w) // 2
        fd.rounded_rectangle([pill_x, 22, pill_x + pill_w, 90], radius=34, fill=(14, 40, 65, 255))
        fd.ellipse([pill_x + 12, 32, pill_x + 62, 82], fill=(246, 200, 0, 255))
        fd.text((pill_x + 21, 38), num, font=get_font(28, bold=True), fill=(14, 40, 65, 255))
        fd.text((pill_x + 76, 36), title, font=f_step, fill=(255, 255, 255, 255))

        # Bottom caption
        tw = fd.textlength(sub, font=f_sub)
        fd.text((px + (pw - tw) / 2, py + ph + 16), sub, font=f_sub, fill=(40, 58, 82, 255))

        # Connector arrow between phones
        if idx < len(items) - 1:
            ax1 = px + pw + 18
            ax2 = px + pw + gap - 18
            ay = py + ph // 2
            fd.line([(ax1, ay), (ax2 - 14, ay)], fill=(217, 93, 57, 235), width=8)
            fd.polygon([(ax2, ay), (ax2 - 22, ay - 15), (ax2 - 22, ay + 15)], fill=(217, 93, 57, 235))

    flow_path = os.path.join(OUT_DIR, "ux_5phones_flow.png")
    flow.save(flow_path)
    print("Built:", flow_path)

    # Dual theme pair (Light Sensor + Dark AI) for UI/UX Design System slide
    dw, dh = 1900, 1280
    dual = Image.new("RGBA", (dw, dh), (0, 0, 0, 0))
    dd = ImageDraw.Draw(dual)
    p_light = imgs["sensor"].resize((540, int(540 * imgs["sensor"].height / imgs["sensor"].width)), Image.LANCZOS)
    p_dark = imgs["ai_voice"].resize((540, int(540 * imgs["ai_voice"].height / imgs["ai_voice"].width)), Image.LANCZOS)
    dual.alpha_composite(p_light, (120, 75))
    dual.alpha_composite(p_dark, (dw - 120 - p_dark.width, 75))

    # Center hysteresis connector badge
    cx, cy = dw // 2, dh // 2 - 20
    dd.rounded_rectangle([cx - 210, cy - 115, cx + 210, cy + 115], radius=28, fill=(14, 40, 65, 245), outline=(246, 200, 0, 255), width=5)
    t1 = "AUTO-THEME LUX"
    t2 = "> 80 Lux  |  < 10 Lux"
    t3 = "10 - 80 Lux Deadband"
    for txt, dy, fnt, col in [
        (t1, -78, get_font(30, bold=True), (246, 200, 0, 255)),
        (t2, -16, get_font(30, bold=True), (255, 255, 255, 255)),
        (t3, 46, get_font(24, bold=False), (190, 212, 236, 255)),
    ]:
        wtxt = dd.textlength(txt, font=fnt)
        dd.text((cx - wtxt / 2, cy + dy), txt, font=fnt, fill=col)

    # Labels under phones
    for lbl, lx in [("Light Mode (Terang)", 120 + 270), ("Dark Mode (Redup/Malam)", dw - 120 - 270)]:
        fl = get_font(30, bold=True)
        wl = dd.textlength(lbl, font=fl)
        dd.text((lx - wl / 2, dh - 64), lbl, font=fl, fill=(14, 40, 65, 255))

    dual_path = os.path.join(OUT_DIR, "dual_theme_pair.png")
    dual.save(dual_path)
    print("Built:", dual_path)


def build_charts():
    plt.rcParams["font.family"] = "DejaVu Sans"

    # 1. ContextFusionScorer 40/25/15/20 Infographic (exact 5.51 : 3.17 aspect = 1653x951 @ 300dpi)
    fig, ax = plt.subplots(figsize=(5.51, 3.17), dpi=300)
    fig.patch.set_facecolor(BG_LIGHT)
    ax.set_facecolor(BG_LIGHT)
    labels = ["Mood & AI\n(S_mood)", "Cuaca Real-Time\n(S_cuaca)", "Jarak Haversine\n(S_jarak)", "Cahaya & Waktu\n(S_siang_malam)"]
    vals = [40, 25, 20, 15]
    cols = [SANTAP_ORANGE, ITS_BLUE, SANTAP_GREEN, ITS_GOLD]
    y = np.arange(len(labels))[::-1]
    bars = ax.barh(y, vals, height=0.58, color=cols, edgecolor="none", zorder=3)
    for bar, v in zip(bars, vals):
        ax.text(v + 1.4, bar.get_y() + bar.get_height() / 2, f"{v}%", va="center", ha="left",
                fontsize=11.5, fontweight="bold", color=TEXT_DARK)
    ax.set_yticks(y)
    ax.set_yticklabels(labels, fontsize=9, fontweight="bold", color=TEXT_DARK)
    ax.set_xlim(0, 52)
    ax.set_xticks([])
    for s in ["top", "right", "bottom"]:
        ax.spines[s].set_visible(False)
    ax.spines["left"].set_color("#CBD5E1")
    ax.set_title("Bobot ContextFusionScorer (Total 100%)", fontsize=11.5, fontweight="bold", color=ITS_NAVY, loc="left", pad=12)
    # Pin legend at bottom
    fig.text(0.04, 0.04, "Pin Skor:   ● Hijau >= 75    ● Kuning 50-74    ● Abu-abu < 50",
             fontsize=8.2, fontweight="bold", color=ITS_NAVY,
             bbox=dict(boxstyle="round,pad=0.35", facecolor="#E8F1FA", edgecolor="#BBD6F0"))
    plt.subplots_adjust(left=0.32, right=0.96, top=0.84, bottom=0.19)
    p1 = os.path.join(OUT_DIR, "chart_context_fusion.png")
    fig.savefig(p1, dpi=300)
    plt.close(fig)
    print("Built:", p1)

    # 2. AI Evals & Kaggle Parity Benchmark (5.51 x 3.17)
    fig, ax = plt.subplots(figsize=(5.51, 3.17), dpi=300)
    fig.patch.set_facecolor(BG_LIGHT)
    ax.axis("off")
    ax.set_xlim(0, 10)
    ax.set_ylim(0, 6)
    ax.text(0.25, 5.45, "Benchmark Hybrid AI & Kaggle ML", fontsize=12, fontweight="bold", color=ITS_NAVY)

    cards = [
        (0.25, 3.1, 4.5, 2.0, "85.15%", "Macro-F1 (5-Fold CV)", "Kaggle TF-IDF + LogReg 152.6 KB", ITS_NAVY),
        (5.15, 3.1, 4.6, 2.0, "10 / 10", "Parity Python vs Java 11", "Delta max 0.000005 | 1.47 ms", SANTAP_GREEN),
        (0.25, 0.55, 4.5, 2.1, "100%", "Live Gemini Code-Evals", "7/7 trace lulus ID-grounding", SANTAP_ORANGE),
        (5.15, 0.55, 4.6, 2.1, "60 Kasus", "Synthetic Stress Suite", "Negasi, budget ketat, prompt edge", ITS_BLUE),
    ]
    for cx, cy, cw, ch, big, title, sub, accent in cards:
        box = FancyBboxPatch((cx, cy), cw, ch, boxstyle="round,pad=0.12,rounding_size=0.22",
                             facecolor="#FFFFFF", edgecolor="#D8E2EE", linewidth=1.2)
        ax.add_patch(box)
        bar = FancyBboxPatch((cx, cy), 0.16, ch, boxstyle="round,pad=0.0,rounding_size=0.08",
                             facecolor=accent, edgecolor="none")
        ax.add_patch(bar)
        ax.text(cx + 0.42, cy + ch - 0.65, big, fontsize=16, fontweight="bold", color=accent)
        ax.text(cx + 0.42, cy + ch - 1.22, title, fontsize=8.8, fontweight="bold", color=TEXT_DARK)
        ax.text(cx + 0.42, cy + 0.25, sub, fontsize=7.2, color=TEXT_MUTED)
    plt.subplots_adjust(left=0, right=1, top=1, bottom=0)
    p2 = os.path.join(OUT_DIR, "chart_ai_evals.png")
    fig.savefig(p2, dpi=300)
    plt.close(fig)
    print("Built:", p2)

    # 3. Hardware & APK QA/QC Gate Scorecard (5.51 x 3.17)
    fig, ax = plt.subplots(figsize=(5.51, 3.17), dpi=300)
    fig.patch.set_facecolor(BG_LIGHT)
    ax.axis("off")
    ax.set_xlim(0, 10)
    ax.set_ylim(0, 6)
    ax.text(0.25, 5.45, "QA / QC Release Gate (main @ b9219b6)", fontsize=11.5, fontweight="bold", color=ITS_NAVY)

    rows = [
        ("Automated QA Gate (run-santap-qa.ps1)", "11 / 11 PASS", SANTAP_GREEN),
        ("Audit Statis 43 File Java (Sensor & HTTPS)", "0 Pelanggaran", SANTAP_GREEN),
        ("Latensi Offline Fallback (Target < 300 ms)", "9 ms (33x cepat)", ITS_BLUE),
        ("Stabilitas Emulator Android (Logcat)", "0 Crash / 0 ANR", SANTAP_GREEN),
        ("Artefak APK Debug Teruji (Demo Ready)", "8.74 MB", SANTAP_ORANGE),
    ]
    for i, (label, badge, col) in enumerate(rows):
        ry = 4.42 - i * 0.94
        bg = FancyBboxPatch((0.25, ry), 9.5, 0.72, boxstyle="round,pad=0.04,rounding_size=0.14",
                            facecolor="#FFFFFF", edgecolor="#DCE5F0", linewidth=1.0)
        ax.add_patch(bg)
        ax.text(0.50, ry + 0.36, label, va="center", fontsize=8.2, fontweight="bold", color=TEXT_DARK)
        pill = FancyBboxPatch((6.85, ry + 0.12), 2.70, 0.48, boxstyle="round,pad=0.02,rounding_size=0.18",
                              facecolor=col, edgecolor="none")
        ax.add_patch(pill)
        ax.text(8.20, ry + 0.36, badge, va="center", ha="center", fontsize=8.0, fontweight="bold", color="#FFFFFF")
    plt.subplots_adjust(left=0, right=1, top=1, bottom=0)
    p3 = os.path.join(OUT_DIR, "chart_qa_gate.png")
    fig.savefig(p3, dpi=300)
    plt.close(fig)
    print("Built:", p3)

    # 4. Shake-to-SANTAP Accelerometer Waveform Diagram (Slide 6)
    fig, ax = plt.subplots(figsize=(7.6, 3.0), dpi=300)
    fig.patch.set_facecolor("#FFFFFF")
    ax.set_facecolor("#FAFCFF")
    t = np.linspace(0, 3.0, 400)
    sig = 0.8 + 0.35 * np.sin(8 * t) + 0.15 * np.cos(17 * t)
    # Two strong shake peaks inside 700ms window
    sig += 14.5 * np.exp(-((t - 0.85) / 0.08) ** 2)
    sig += 13.8 * np.exp(-((t - 1.28) / 0.09) ** 2)
    # False smaller bump inside debounce window
    sig += 12.6 * np.exp(-((t - 1.75) / 0.08) ** 2)

    ax.axvspan(1.28, 2.28, color="#FEE2E2", alpha=0.55, label="Debounce 1000 ms (blokir pemicu ganda)")
    ax.axhline(12.0, color=SANTAP_ORANGE, linestyle="--", linewidth=1.6, label="Threshold Δg > 12.0 m/s²")
    ax.plot(t, sig, color=ITS_NAVY, linewidth=2.2)
    ax.scatter([0.85, 1.28], [15.4, 14.6], color=SANTAP_GREEN, s=55, zorder=5)
    ax.annotate("Peak 1", xy=(0.85, 15.5), xytext=(0.45, 16.5), fontsize=8.5, fontweight="bold", color=SANTAP_GREEN)
    ax.annotate("Peak 2 -> Trigger Shake!", xy=(1.28, 14.7), xytext=(1.38, 16.4), fontsize=8.5, fontweight="bold", color=SANTAP_ORANGE,
                arrowprops=dict(arrowstyle="->", color=SANTAP_ORANGE, lw=1.2))
    ax.annotate("Diabaikan\n(Debounce)", xy=(1.75, 13.4), xytext=(2.05, 14.2), fontsize=7.8, color="#B91C1C",
                arrowprops=dict(arrowstyle="->", color="#B91C1C", lw=1.0))
    ax.set_ylim(0, 18.8)
    ax.set_xlim(0, 3.0)
    ax.set_xlabel("Waktu (detik)", fontsize=9, fontweight="bold", color=TEXT_DARK)
    ax.set_ylabel("Linear Accel Δg (m/s²)", fontsize=9, fontweight="bold", color=TEXT_DARK)
    ax.set_title("Low-Pass Gravity Filter + Deteksi 2 Puncak ShakeDetector.java", fontsize=10.5, fontweight="bold", color=ITS_NAVY, loc="left")
    ax.legend(loc="lower right", fontsize=7.6, frameon=True, facecolor="#FFFFFF")
    ax.grid(True, linestyle=":", alpha=0.45)
    for s in ["top", "right"]:
        ax.spines[s].set_visible(False)
    plt.tight_layout()
    p4 = os.path.join(OUT_DIR, "diagram_shake_waveform.png")
    fig.savefig(p4, dpi=300)
    plt.close(fig)
    print("Built:", p4)

    # 5. Lux Hysteresis Diagram (Slide 7)
    fig, ax = plt.subplots(figsize=(7.6, 2.6), dpi=300)
    fig.patch.set_facecolor("#FFFFFF")
    ax.axis("off")
    ax.set_xlim(0, 12)
    ax.set_ylim(0, 4.2)
    ax.text(0.15, 3.72, "Kurva Hysteresis Ambient Light (TYPE_LIGHT) & Konteks Atmosfer", fontsize=11, fontweight="bold", color=ITS_NAVY)

    zones = [
        (0.15, 0.5, 2.75, 2.8, "< 10 Lux", "DARK MODE", "Otomatis redup +\nboost kuliner malam", "#1E293B", "#F8FAFC", "#F6C800"),
        (3.15, 0.5, 2.85, 2.8, "10 - 80 Lux", "DEADBAND", "Pertahankan tema\n(anti-flicker UI)", "#E2E8F0", "#0F172A", "#005AA7"),
        (6.25, 0.5, 2.65, 2.8, "> 80 Lux", "LIGHT MODE", "Tema terang +\nkonteks siang normal", "#FEF3C7", "#78350F", "#D97706"),
        (9.15, 0.5, 2.70, 2.8, "> 1000 Lux", "SIANG TERIK", "Boost indoor AC &\nminuman segar", "#FFEDD5", "#9A3412", "#D95D39"),
    ]
    for zx, zy, zw, zh, rng, title, desc, bg, fg, accent in zones:
        b = FancyBboxPatch((zx, zy), zw, zh, boxstyle="round,pad=0.05,rounding_size=0.22",
                           facecolor=bg, edgecolor=accent, linewidth=2.0)
        ax.add_patch(b)
        ax.text(zx + zw / 2, zy + zh - 0.50, rng, ha="center", fontsize=11, fontweight="bold", color=accent)
        ax.text(zx + zw / 2, zy + zh - 1.10, title, ha="center", fontsize=9.5, fontweight="bold", color=fg)
        ax.text(zx + zw / 2, zy + 0.65, desc, ha="center", va="center", fontsize=8.0, color=fg)
    plt.subplots_adjust(left=0, right=1, top=1, bottom=0)
    p5 = os.path.join(OUT_DIR, "diagram_lux_hysteresis.png")
    fig.savefig(p5, dpi=300)
    plt.close(fig)
    print("Built:", p5)

    # 6. 3-Tier Hybrid AI + Real Kaggle Confusion Matrix Composite (7.84 : 5.73 = 1568x1146 for Slide 9)
    cm_path = os.path.join(WORKSPACE, "kaggle", "outputs", "confusion_matrix_emotion.png")
    fig = plt.figure(figsize=(7.84, 5.73), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")

    # Top half: 3-Tier pipeline boxes
    ax_top = fig.add_axes([0.03, 0.63, 0.94, 0.34])
    ax_top.axis("off")
    ax_top.set_xlim(0, 12)
    ax_top.set_ylim(0, 3.6)
    ax_top.text(0.1, 3.15, "Arsitektur 3-Tier Hybrid AI SANTAP (Zero Single Point of Failure)", fontsize=10.8, fontweight="bold", color=ITS_NAVY)

    tiers = [
        (0.1, 0.25, 3.55, 2.55, "TIER 0: INSTAN", "OfflineMoodLexicon", "< 3 ms | 0 API\nNegation-aware ID", SANTAP_GREEN),
        (4.2, 0.25, 3.55, 2.55, "TIER 1: ON-DEVICE ML", "Kaggle TF-IDF + LogReg", "1.47 ms | 152.6 KB\nMacro-F1 85.15%", ITS_BLUE),
        (8.3, 0.25, 3.55, 2.55, "TIER 2: CLOUD AI", "Live Gemini 3.5 Flash", "6 Alasan Unik + Voice\nID-Grounding Guard", SANTAP_ORANGE),
    ]
    for tx, ty, tw, th, head, name, desc, col in tiers:
        box = FancyBboxPatch((tx, ty), tw, th, boxstyle="round,pad=0.06,rounding_size=0.22",
                             facecolor="#F8FAFC", edgecolor=col, linewidth=2.0)
        ax_top.add_patch(box)
        hdr = FancyBboxPatch((tx, ty + th - 0.62), tw, 0.62, boxstyle="round,pad=0.06,rounding_size=0.18",
                             facecolor=col, edgecolor="none")
        ax_top.add_patch(hdr)
        ax_top.text(tx + tw / 2, ty + th - 0.32, head, ha="center", va="center", fontsize=8.2, fontweight="bold", color="#FFFFFF")
        ax_top.text(tx + tw / 2, ty + 1.32, name, ha="center", va="center", fontsize=8.8, fontweight="bold", color=TEXT_DARK)
        ax_top.text(tx + tw / 2, ty + 0.56, desc, ha="center", va="center", fontsize=7.6, color=TEXT_MUTED)
    for ax_x in [3.78, 7.88]:
        ax_top.annotate("", xy=(ax_x + 0.36, 1.5), xytext=(ax_x, 1.5),
                        arrowprops=dict(arrowstyle="->", color=ITS_NAVY, lw=2.2))

    # Bottom half: real Kaggle Confusion Matrix image
    ax_bot = fig.add_axes([0.06, 0.03, 0.88, 0.57])
    ax_bot.axis("off")
    if os.path.exists(cm_path):
        cm_img = Image.open(cm_path)
        ax_bot.imshow(cm_img)
    p6 = os.path.join(OUT_DIR, "diagram_3tier_ai.png")
    fig.savefig(p6, dpi=240)
    plt.close(fig)
    print("Built:", p6)

    # 7. Background EDA Card (Slide 3)
    eda_path = os.path.join(WORKSPACE, "kaggle", "outputs", "borapajo_comfort_food_eda.png")
    fig = plt.figure(figsize=(6.8, 4.8), dpi=240)
    fig.patch.set_facecolor("#FFFFFF")
    ax_e = fig.add_axes([0.04, 0.14, 0.92, 0.78])
    ax_e.axis("off")
    if os.path.exists(eda_path):
        ax_e.imshow(Image.open(eda_path))
    fig.text(0.5, 0.945, "Bukti Empiris: Hubungan Mood & Comfort Food Mahasiswa (Kaggle BoraPajo)",
             ha="center", fontsize=9.8, fontweight="bold", color=ITS_NAVY)
    fig.text(0.5, 0.045, "Sumber: BoraPajo Food Choices Dataset  |  Landasan: Iyengar & Lepper (2000), Olsen (2017), Biswas (2017)",
             ha="center", fontsize=7.6, color=TEXT_MUTED)
    p7 = os.path.join(OUT_DIR, "chart_problem_eda.png")
    fig.savefig(p7, dpi=240)
    plt.close(fig)
    print("Built:", p7)


if __name__ == "__main__":
    build_all_iphones()
    build_charts()
    print("ALL PRESENTATION ASSETS GENERATED SUCCESSFULLY.")
