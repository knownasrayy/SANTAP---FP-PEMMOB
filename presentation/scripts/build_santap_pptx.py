"""
Revise TEMPLATE PPT VERSI 1 Mobile 2026.pptx into SANTAP_Presentasi_Mobile_2026.pptx.
Preserves official ITS Mobile 2026 branding/backgrounds, prunes duplicate/blank filler slides,
replaces all Lorem Ipsum with concise SANTAP content, adds interactive TOC slide-jump links,
embeds high-DPI iPhone 16 Pro mockups, technical charts, and the playable HyperFrames MP4 demo video.
"""
import os
from pptx import Presentation
from pptx.util import Inches, Pt
from pptx.dml.color import RGBColor
from pptx.enum.text import PP_ALIGN, MSO_ANCHOR
from pptx.enum.shapes import MSO_SHAPE

WORKSPACE = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
TEMPLATE_PATH = os.path.join(WORKSPACE, "TEMPLATE PPT VERSI 1 Mobile 2026.pptx")
OUT_PATH = os.path.join(WORKSPACE, "SANTAP_Presentasi_Mobile_2026.pptx")
ASSETS = os.path.join(WORKSPACE, "presentation", "assets")
LOGO_PATH = os.path.join(WORKSPACE, "LOGO SANTAP.png")
VIDEO_PATH = os.path.join(WORKSPACE, "demo_video", "SANTAP_Product_Demo.mp4")
POSTER_PATH = os.path.join(WORKSPACE, "demo_video", "poster_frame.png")

# ITS + SANTAP harmonized palette
C_NAVY = RGBColor(0x0E, 0x28, 0x41)
C_BLUE = RGBColor(0x00, 0x5A, 0xA7)
C_GOLD = RGBColor(0xF6, 0xC8, 0x00)
C_ORANGE = RGBColor(0xD9, 0x5D, 0x39)
C_GREEN = RGBColor(0x1F, 0x7A, 0x63)
C_WHITE = RGBColor(0xFF, 0xFF, 0xFF)
C_LIGHT = RGBColor(0xF5, 0xF8, 0xFC)
C_TEXT = RGBColor(0x16, 0x29, 0x3F)
C_MUTED = RGBColor(0x4C, 0x60, 0x78)
C_SOFT_WHITE = RGBColor(0xDC, 0xE8, 0xF6)
C_BORDER = RGBColor(0xD2, 0xDF, 0xEE)

FONT_MAIN = "Segoe UI"


def delete_slide(prs, index):
    rId = prs.slides._sldIdLst[index].rId
    prs.part.drop_rel(rId)
    del prs.slides._sldIdLst[index]


def move_slide(prs, old_idx, new_idx):
    sldIdLst = prs.slides._sldIdLst
    el = sldIdLst[old_idx]
    sldIdLst.remove(el)
    sldIdLst.insert(new_idx, el)


def remove_shape(shape):
    sp = shape._element
    sp.getparent().remove(sp)


def find_shape_by_name(slide, name):
    for sh in slide.shapes:
        if sh.name == name:
            return sh
    return None


def set_text(shape, lines, size_pt=20, color=C_TEXT, bold=False, align=PP_ALIGN.LEFT,
             line_spacing=1.22, space_after=6, font_name=FONT_MAIN):
    tf = shape.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.margin_left = Inches(0.06)
    tf.margin_right = Inches(0.06)
    tf.margin_top = Inches(0.04)
    tf.margin_bottom = Inches(0.04)
    if isinstance(lines, str):
        lines = [lines]
    for i, item in enumerate(lines):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.alignment = align
        p.line_spacing = line_spacing
        p.space_after = Pt(space_after)
        if isinstance(item, tuple):
            # (bold_prefix, regular_rest)
            lead, rest = item
            r1 = p.add_run()
            r1.text = lead
            r1.font.name = font_name
            r1.font.size = Pt(size_pt)
            r1.font.bold = True
            r1.font.color.rgb = color
            r2 = p.add_run()
            r2.text = rest
            r2.font.name = font_name
            r2.font.size = Pt(size_pt)
            r2.font.bold = False
            r2.font.color.rgb = color
        else:
            r = p.add_run()
            r.text = item
            r.font.name = font_name
            r.font.size = Pt(size_pt)
            r.font.bold = bold
            r.font.color.rgb = color


def add_box(slide, left, top, width, height, fill_rgb=None, line_rgb=None, line_pt=1.5, rounded=True):
    st = MSO_SHAPE.ROUNDED_RECTANGLE if rounded else MSO_SHAPE.RECTANGLE
    sh = slide.shapes.add_shape(st, Inches(left), Inches(top), Inches(width), Inches(height))
    if rounded and len(sh.adjustments) > 0:
        sh.adjustments[0] = 0.08
    if fill_rgb is not None:
        sh.fill.solid()
        sh.fill.fore_color.rgb = fill_rgb
    else:
        sh.fill.background()
    if line_rgb is not None:
        sh.line.color.rgb = line_rgb
        sh.line.width = Pt(line_pt)
    else:
        sh.line.fill.background()
    return sh


def add_textbox(slide, left, top, width, height, lines, size_pt=20, color=C_TEXT,
                bold=False, align=PP_ALIGN.LEFT, line_spacing=1.22, space_after=6):
    tb = slide.shapes.add_textbox(Inches(left), Inches(top), Inches(width), Inches(height))
    set_text(tb, lines, size_pt=size_pt, color=color, bold=bold, align=align,
             line_spacing=line_spacing, space_after=space_after)
    return tb


def add_picture_fit(slide, img_path, left, top, max_w, max_h):
    from PIL import Image
    with Image.open(img_path) as im:
        iw, ih = im.size
    ratio = iw / ih
    box_ratio = max_w / max_h
    if ratio > box_ratio:
        w = max_w
        h = max_w / ratio
        x = left
        y = top + (max_h - h) / 2.0
    else:
        h = max_h
        w = max_h * ratio
        x = left + (max_w - w) / 2.0
        y = top
    return slide.shapes.add_picture(img_path, Inches(x), Inches(y), width=Inches(w), height=Inches(h))


def add_slide_nav_pill(slide, slide_num, total_slides, toc_slide=None, dark_bg=False):
    """Add compact slide counter pill + clickable 'Menu' jump back to TOC."""
    pill_fill = RGBColor(0x16, 0x3A, 0x60) if dark_bg else RGBColor(0xE8, 0xF0, 0xFA)
    pill_fg = C_GOLD if dark_bg else C_NAVY
    sh = add_box(slide, 17.55, 10.42, 1.65, 0.44, fill_rgb=pill_fill, line_rgb=None, rounded=True)
    sh.adjustments[0] = 0.45
    tf = sh.text_frame
    tf.clear()
    tf.vertical_anchor = MSO_ANCHOR.MIDDLE
    p = tf.paragraphs[0]
    p.alignment = PP_ALIGN.CENTER
    r = p.add_run()
    r.text = f"TOC  |  {slide_num:02d}/{total_slides:02d}"
    r.font.name = FONT_MAIN
    r.font.size = Pt(13)
    r.font.bold = True
    r.font.color.rgb = pill_fg
    if toc_slide is not None:
        sh.click_action.target_slide = toc_slide


def build_deck():
    prs = Presentation(TEMPLATE_PATH)
    # Original 18 slides (0-indexed 0..17):
    # Delete unwanted template duplicates/fillers from highest index down:
    # Drop 18 (idx 17), 16 (idx 15), 2 (idx 1)
    delete_slide(prs, 17)  # Tpl 18 (ITS logo only)
    delete_slide(prs, 15)  # Tpl 16 (blank blue)
    delete_slide(prs, 1)   # Tpl 2 (duplicate cover)
    # Now we have 15 slides:
    # 0: Tpl 1 (Cover)
    # 1: Tpl 3 (TOC)
    # 2: Tpl 4 (Background)
    # 3: Tpl 5 (4 Sensors Overview)
    # 4: Tpl 6 (Sensor 1 Maps)
    # 5: Tpl 7 (Sensor 2 Shake)
    # 6: Tpl 8 (Sensor 3 Light)
    # 7: Tpl 9 (Sensor 4 Compass)
    # 8: Tpl 10 (Code Hybrid AI)
    # 9: Tpl 11 (Code 2 Formula + QA)
    # 10: Tpl 12 (UI/UX Design System)
    # 11: Tpl 13 (Demo Fungsi)   <-- move after Tpl 14!
    # 12: Tpl 14 (Clean Light)   <-- make Slide 12 (UI/UX 5-iPhone Flow)
    # 13: Tpl 15 (Clean White)   <-- make Slide 14 (Demo Product Video)
    # 14: Tpl 17 (Terima Kasih)
    move_slide(prs, 12, 11)  # Swap Tpl 14 ahead of Tpl 13

    slides = list(prs.slides)
    total = len(slides)
    assert total == 15, f"Expected 15 slides, got {total}"
    toc_slide = slides[1]

    # =========================================================================
    # SLIDE 1: COVER (Tpl 1)
    # =========================================================================
    s1 = slides[0]
    pic_bldg = find_shape_by_name(s1, "Google Shape;16;p1")
    if pic_bldg:
        remove_shape(pic_bldg)
    add_picture_fit(s1, os.path.join(ASSETS, "hero_3phones_cover.png"), 0.45, 1.65, 8.35, 8.25)
    add_picture_fit(s1, LOGO_PATH, 9.00, 1.80, 1.42, 1.42)

    sp_title = find_shape_by_name(s1, "Google Shape;23;p1")
    sp_title.left, sp_title.top, sp_title.width, sp_title.height = Inches(10.62), Inches(1.74), Inches(7.80), Inches(1.50)
    set_text(sp_title, "SANTAP", size_pt=82, color=C_WHITE, bold=True)

    sp_sub = find_shape_by_name(s1, "Google Shape;24;p1")
    sp_sub.left, sp_sub.top, sp_sub.width, sp_sub.height = Inches(9.00), Inches(3.52), Inches(9.65), Inches(1.85)
    set_text(
        sp_sub,
        [
            "Sistem Analisis Tempat Makan Berdasarkan Atmosfer & Perasaan",
            "Android Native Java 11  |  4 Hardware Sensors  |  3-Tier Hybrid AI",
        ],
        size_pt=20.5,
        color=C_SOFT_WHITE,
        bold=False,
        line_spacing=1.32,
        space_after=10,
    )
    pill1 = add_box(s1, 9.00, 5.65, 8.85, 0.64, fill_rgb=C_ORANGE, rounded=True)
    pill1.adjustments[0] = 0.45
    set_text(pill1, "Pilih Tempat Makan Sesuai Cuaca & Mood Tanpa Bingung", size_pt=18, color=C_WHITE, bold=True, align=PP_ALIGN.CENTER)
    pill1.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE

    sp_team = find_shape_by_name(s1, "Google Shape;25;p1")
    sp_team.left, sp_team.top, sp_team.width, sp_team.height = Inches(9.00), Inches(8.16), Inches(6.05), Inches(1.85)
    set_text(
        sp_team,
        [
            ("M. Faqih Ridho ", "(5027241123)"),
            ("Rayhan Agnan Kusuma ", "(502724101)"),
            ("Ni'mah Fauziyyah Atok ", "(502724102)"),
            ("Final Project Pemrograman Mobile  |  ITS 2026", ""),
        ],
        size_pt=16.5,
        color=C_WHITE,
        line_spacing=1.22,
        space_after=3,
    )
    sp_team.text_frame.paragraphs[3].runs[0].font.color.rgb = C_GOLD

    # =========================================================================
    # SLIDE 2: TABLE OF CONTENT (Tpl 3 - Interactive Hyperlinked TOC)
    # =========================================================================
    s2 = slides[1]
    toc_map = [
        ("Google Shape;68;p3", "01  Background & Masalah", slides[2]),
        ("Google Shape;70;p3", "02  4 Hardware Sensors & Prinsip", slides[3]),
        ("Google Shape;73;p3", "03  Detail 4 Sensor & Peta", slides[4]),
        ("Google Shape;69;p3", "04  Arsitektur Kode & Hybrid AI", slides[8]),
        ("Google Shape;71;p3", "05  UI/UX & Prototype iPhone", slides[10]),
        ("Google Shape;72;p3", "06  Alur & Video Demo Produk", slides[12]),
    ]
    for sh_name, label, target in toc_map:
        sh = find_shape_by_name(s2, sh_name)
        if sh:
            sh.width = Inches(6.95)
            set_text(sh, label, size_pt=30, color=C_NAVY, bold=True)
            sh.click_action.target_slide = target

    add_textbox(
        s2, 2.0, 9.25, 16.0, 0.50,
        "Mode Interaktif: Klik topik mana saja di atas saat Slide Show untuk langsung melompat ke bagian terkait.",
        size_pt=17, color=C_BLUE, bold=True, align=PP_ALIGN.CENTER,
    )

    # =========================================================================
    # SLIDE 3: BACKGROUND APLIKASI (Tpl 4)
    # =========================================================================
    s3 = slides[2]
    sp_bg_t = find_shape_by_name(s3, "Google Shape;85;p4")
    sp_bg_t.left, sp_bg_t.top, sp_bg_t.width, sp_bg_t.height = Inches(0.80), Inches(1.85), Inches(9.50), Inches(1.15)
    set_text(sp_bg_t, "Background Aplikasi", size_pt=56, color=C_WHITE, bold=True)

    sp_bg_sub = find_shape_by_name(s3, "Google Shape;87;p4")
    sp_bg_sub.left, sp_bg_sub.top, sp_bg_sub.width, sp_bg_sub.height = Inches(0.82), Inches(3.25), Inches(9.30), Inches(0.65)
    set_text(sp_bg_sub, "Mengapa Memilih Makan Saat Stres atau Hujan Terasa Sulit?", size_pt=23, color=C_GOLD, bold=True)

    sp_bg_body = find_shape_by_name(s3, "Google Shape;86;p4")
    sp_bg_body.left, sp_bg_body.top, sp_bg_body.width, sp_bg_body.height = Inches(0.82), Inches(4.15), Inches(9.20), Inches(5.30)
    set_text(
        sp_bg_body,
        [
            ("• Choice Overload & Decision Fatigue: ", "Terlalu banyak opsi menurunkan kepuasan memilih, terutama saat lelah di sore/malam hari (Iyengar & Lepper 2000; Olsen et al. 2017)."),
            ("• Peta Konvensional Abai Konteks: ", "Rating statis tidak membaca stres, suhu hujan, maupun pencahayaan sekitar (Gibson 2006; Biswas et al. 2017)."),
            ("• Solusi SANTAP: ", "Aplikasi Android Native (Java 11) yang memadukan 4 sensor fisik, cuaca Open-Meteo, dan 3-Tier Hybrid AI pada 36 POI kuliner Surabaya."),
            ("• Dampak Nyata: ", "Keputusan makan personal dalam < 3 ketukan, mendukung UMKM lokal, serta tetap responsif tanpa internet."),
        ],
        size_pt=19, color=C_WHITE, line_spacing=1.28, space_after=14,
    )
    # Right visual card holding real BoraPajo EDA chart
    card3 = add_box(s3, 10.45, 2.25, 8.75, 6.70, fill_rgb=C_WHITE, line_rgb=C_GOLD, line_pt=2.5, rounded=True)
    add_picture_fit(s3, os.path.join(ASSETS, "chart_problem_eda.png"), 10.65, 2.45, 8.35, 6.30)
    add_slide_nav_pill(s3, 3, total, toc_slide, dark_bg=True)

    # =========================================================================
    # SLIDE 4: OVERVIEW 4 HARDWARE SENSORS & 5 PRINSIP EMAS (Tpl 5)
    # =========================================================================
    s4 = slides[3]
    sp_s4_t = find_shape_by_name(s4, "Google Shape;103;p5")
    sp_s4_t.left, sp_s4_t.top, sp_s4_t.width, sp_s4_t.height = Inches(0.80), Inches(1.72), Inches(13.10), Inches(0.95)
    set_text(sp_s4_t, "4 Hardware Sensors & 5 Prinsip Emas", size_pt=42, color=C_WHITE, bold=True)

    sp_s4_sub = find_shape_by_name(s4, "Google Shape;105;p5")
    sp_s4_sub.left, sp_s4_sub.top, sp_s4_sub.width, sp_s4_sub.height = Inches(0.80), Inches(2.74), Inches(12.20), Inches(0.55)
    set_text(sp_s4_sub, "Melampaui syarat minimal 3 sensor + 1 Maps dengan lifecycle hygiene perkuliahan", size_pt=20, color=C_GOLD, bold=True)

    sp_s4_b = find_shape_by_name(s4, "Google Shape;104;p5")
    sp_s4_b.left, sp_s4_b.top, sp_s4_b.width, sp_s4_b.height = Inches(0.80), Inches(3.52), Inches(11.80), Inches(6.00)
    set_text(
        sp_s4_b,
        [
            ("01  GPS + OpenStreetMap (osmdroid): ", "Lokasi presisi, cuaca Open-Meteo, 36 POI Surabaya, dan fallback kampus dalam gedung."),
            ("02  Accelerometer (TYPE_ACCELEROMETER): ", "Shake-to-SANTAP dengan low-pass gravity filter (Δg > 12 m/s², 2-peak, debounce 1000 ms)."),
            ("03  Ambient Light (TYPE_LIGHT): ", "Auto-Theme Hysteresis (<10 Lux Dark / >80 Lux Light) + deteksi siang terik >1000 Lux."),
            ("04  Magnetometer + Accelerometer: ", "Kompas digital 360 derajat (getRotationMatrix + getOrientation) penunjuk lokasi makan."),
            ("5 Prinsip Emas Kuliah: ", "SENSOR_DELAY_UI, register onResume(), unregister onPause(), zero allocation, dan android:required=\"false\"."),
        ],
        size_pt=18.5, color=C_WHITE, line_spacing=1.26, space_after=11,
    )
    add_picture_fit(s4, os.path.join(ASSETS, "iphone_sensor.png"), 14.35, 1.75, 4.55, 8.35)
    add_slide_nav_pill(s4, 4, total, toc_slide, dark_bg=True)

    # =========================================================================
    # SLIDE 5: SENSOR 1 - GPS & PETA OSMDROID (Tpl 6)
    # =========================================================================
    s5 = slides[4]
    sp_m_t = find_shape_by_name(s5, "Google Shape;118;p6")
    sp_m_t.left, sp_m_t.top, sp_m_t.width, sp_m_t.height = Inches(0.80), Inches(1.65), Inches(12.20), Inches(1.05)
    set_text(sp_m_t, "Sensor 1: GPS & Peta OSMDroid", size_pt=52, color=C_NAVY, bold=True)

    sp_m_sub = find_shape_by_name(s5, "Google Shape;120;p6")
    sp_m_sub.left, sp_m_sub.top, sp_m_sub.width, sp_m_sub.height = Inches(0.80), Inches(2.80), Inches(12.00), Inches(0.50)
    set_text(sp_m_sub, "Peta Kuliner Interaktif Surabaya Berbasis OpenStreetMap + Dual-Mode ETA", size_pt=22, color=C_BLUE, bold=True)

    # Clean light card behind bullets so bottom vector graphic stays crisp and never clashes with text
    sp_m_b = find_shape_by_name(s5, "Google Shape;119;p6")
    remove_shape(sp_m_b)
    card5 = add_box(s5, 0.80, 3.55, 11.95, 5.65, fill_rgb=C_WHITE, line_rgb=C_BORDER, line_pt=1.8, rounded=True)
    add_textbox(
        s5, 1.15, 3.82, 11.30, 5.15,
        [
            ("• 36 POI Surabaya Terkalibrasi (Room DB): ", "Data kuliner lokal dengan filter radius (500m, 1km, 3km), kategori harga, serta 3 tema peta adaptif (Hangat, Stres Teduh, Segar)."),
            ("• Kode Warna Pin Berbasis Skor AI: ", "Pin Hijau (>= 75 sangat cocok), Pin Kuning (50 - 74 cukup cocok), dan Pin Abu-abu (< 50)."),
            ("• Dual-Mode ETA & Rekomendasi Cuaca: ", "Menampilkan estimasi Jalan Kaki vs Motor secara bersamaan (OSRM) beserta saran praktis saat hujan/gerimis."),
            ("• Ketahanan Sinyal Dalam Ruangan: ", "Menggunakan FusedLocationProviderClient dengan fallback otomatis koordinat Surabaya (-7.2575, 112.7521) agar demo kelas selalu aman."),
        ],
        size_pt=19, color=C_TEXT, line_spacing=1.28, space_after=14,
    )
    add_picture_fit(s5, os.path.join(ASSETS, "iphone_map_dual.png"), 13.55, 1.50, 4.95, 8.85)
    add_slide_nav_pill(s5, 5, total, toc_slide, dark_bg=False)

    # =========================================================================
    # SLIDE 6: SENSOR 2 - ACCELEROMETER / SHAKE-TO-SANTAP (Tpl 7)
    # =========================================================================
    s6 = slides[5]
    # White stage card on top left for waveform diagram
    add_box(s6, 0.86, 1.72, 12.95, 3.85, fill_rgb=C_WHITE, line_rgb=C_BORDER, line_pt=1.5, rounded=True)
    add_picture_fit(s6, os.path.join(ASSETS, "diagram_shake_waveform.png"), 1.05, 1.85, 12.55, 3.60)

    # Adjust lower text shapes to sit cleanly inside lower white card (left of iPhone)
    sp_s2_t = find_shape_by_name(s6, "Google Shape;135;p7")
    sp_s2_t.left, sp_s2_t.top, sp_s2_t.width, sp_s2_t.height = Inches(1.15), Inches(6.02), Inches(12.50), Inches(0.80)
    set_text(sp_s2_t, "Sensor 2: Accelerometer (Shake-to-SANTAP)", size_pt=40, color=C_NAVY, bold=True, align=PP_ALIGN.LEFT)

    sp_s2_b = find_shape_by_name(s6, "Google Shape;136;p7")
    sp_s2_b.left, sp_s2_b.top, sp_s2_b.width, sp_s2_b.height = Inches(1.15), Inches(6.90), Inches(12.40), Inches(2.60)
    set_text(
        sp_s2_b,
        [
            ("• Low-Pass Gravity Filter (ShakeDetector.java): ", "Mengisolasi percepatan linear Δg dari gravitasi bumi (9.81 m/s²)."),
            ("• Anti False-Trigger 2 Puncak: ", "Wajib melewati ambang Δg > 12.0 m/s² sebanyak 2 kali dalam jendela 700 ms + debounce 1000 ms."),
            ("• Weighted Top-6 Shuffle: ", "Kocok HP langsung memunculkan BottomSheet kuliner acak terbaik sesuai mood & cuaca saat itu."),
        ],
        size_pt=18.5, color=C_TEXT, line_spacing=1.26, space_after=10,
    )
    add_picture_fit(s6, os.path.join(ASSETS, "iphone_shake.png"), 14.30, 1.50, 4.85, 8.85)
    add_slide_nav_pill(s6, 6, total, toc_slide, dark_bg=True)

    # =========================================================================
    # SLIDE 7: SENSOR 3 - AMBIENT LIGHT & OPEN-METEO (Tpl 8)
    # =========================================================================
    s7 = slides[6]
    sp_s3_t = find_shape_by_name(s7, "Google Shape;147;p8")
    sp_s3_t.left, sp_s3_t.top, sp_s3_t.width, sp_s3_t.height = Inches(0.85), Inches(1.58), Inches(12.60), Inches(0.95)
    set_text(sp_s3_t, "Sensor 3: Ambient Light & Atmosfer", size_pt=48, color=C_NAVY, bold=True, align=PP_ALIGN.LEFT)

    sp_s3_sub = find_shape_by_name(s7, "Google Shape;150;p8")
    sp_s3_sub.left, sp_s3_sub.top, sp_s3_sub.width, sp_s3_sub.height = Inches(0.85), Inches(2.58), Inches(12.40), Inches(0.48)
    set_text(sp_s3_sub, "Hysteresis Auto-Theme Anti-Flicker (TYPE_LIGHT) + Cuaca Open-Meteo", size_pt=21, color=C_BLUE, bold=True, align=PP_ALIGN.LEFT)

    # Hysteresis visual
    add_box(s7, 0.85, 3.22, 12.40, 4.10, fill_rgb=C_WHITE, line_rgb=C_BORDER, line_pt=1.5, rounded=True)
    add_picture_fit(s7, os.path.join(ASSETS, "diagram_lux_hysteresis.png"), 1.00, 3.32, 12.10, 3.90)

    sp_s3_l = find_shape_by_name(s7, "Google Shape;148;p8")
    sp_s3_l.left, sp_s3_l.top, sp_s3_l.width, sp_s3_l.height = Inches(0.85), Inches(7.55), Inches(6.05), Inches(2.35)
    set_text(
        sp_s3_l,
        [
            ("Landasan Ilmiah (Biswas et al., 2017):", ""),
            ("Pencahayaan sekitar memengaruhi kewaspadaan dan selera makan. Nilai > 1000 Lux otomatis menaikkan skor ruang indoor ber-AC & minuman dingin.", ""),
        ],
        size_pt=17.5, color=C_TEXT, line_spacing=1.24, space_after=6,
    )
    # Fix second line to regular
    sp_s3_l.text_frame.paragraphs[1].runs[0].font.bold = False

    sp_s3_r = find_shape_by_name(s7, "Google Shape;149;p8")
    sp_s3_r.left, sp_s3_r.top, sp_s3_r.width, sp_s3_r.height = Inches(7.15), Inches(7.55), Inches(6.10), Inches(2.35)
    set_text(
        sp_s3_r,
        [
            ("Kalibrasi Cuaca Open-Meteo API:", ""),
            ("Membaca suhu, kelembapan, hujan, dan status siang/malam secara real-time tanpa API key, dilengkapi cache lokal bila koneksi kelas hilang.", ""),
        ],
        size_pt=17.5, color=C_TEXT, line_spacing=1.24, space_after=6,
    )
    sp_s3_r.text_frame.paragraphs[1].runs[0].font.bold = False

    add_picture_fit(s7, os.path.join(ASSETS, "iphone_sensor.png"), 13.85, 1.50, 4.90, 8.85)
    add_slide_nav_pill(s7, 7, total, toc_slide, dark_bg=False)

    # =========================================================================
    # SLIDE 8: SENSOR 4 - MAGNETOMETER & KOMPAS 360 (Tpl 9)
    # =========================================================================
    s8 = slides[7]
    sp_s4_t2 = find_shape_by_name(s8, "Google Shape;164;p9")
    sp_s4_t2.left, sp_s4_t2.top, sp_s4_t2.width, sp_s4_t2.height = Inches(1.92), Inches(1.68), Inches(8.10), Inches(1.05)
    set_text(sp_s4_t2, "Sensor 4: Kompas 360°", size_pt=48, color=C_NAVY, bold=True)

    sp_s4_top = find_shape_by_name(s8, "Google Shape;166;p9")
    sp_s4_top.left, sp_s4_top.top, sp_s4_top.width, sp_s4_top.height = Inches(0.83), Inches(2.90), Inches(8.95), Inches(2.85)
    set_text(
        sp_s4_top,
        [
            ("• Sensor Fusion: ", "Memadukan TYPE_MAGNETIC_FIELD + TYPE_ACCELEROMETER melalui SensorManager.getRotationMatrix() & getOrientation()."),
            ("• Sudut Rotasi Jarum: ", "θ = (Bearing_Target - Azimuth_HP + 360°) mod 360° menunjuk tepat arah lokasi makan."),
            ("• Zero Allocation: ", "Array rotasi dipakai ulang di dalam onSensorChanged() agar bebas garbage collection pause."),
        ],
        size_pt=17.5, color=C_TEXT, line_spacing=1.22, space_after=8,
    )

    sp_s4_p1 = find_shape_by_name(s8, "Google Shape;165;p9")
    sp_s4_p1.left, sp_s4_p1.top, sp_s4_p1.width, sp_s4_p1.height = Inches(0.83), Inches(6.02), Inches(8.90), Inches(0.66)
    set_text(sp_s4_p1, "Integrasi PlaceDetail & Navigasi", size_pt=29, color=C_NAVY, bold=True)

    sp_s4_blue = find_shape_by_name(s8, "Google Shape;167;p9")
    sp_s4_blue.left, sp_s4_blue.top, sp_s4_blue.width, sp_s4_blue.height = Inches(1.10), Inches(7.08), Inches(8.40), Inches(2.70)
    set_text(
        sp_s4_blue,
        [
            ("• Kompas Arah Real-Time: ", "Berputar responsif mengikuti orientasi HP di Peta maupun Detail Tempat."),
            ("• Rekomendasi Menu Instan: ", "Kartu 'Pesan Apa di Sini?', tombol Cocok Banget, Bagikan ajakan, & Mulai Navigasi."),
        ],
        size_pt=19, color=C_WHITE, line_spacing=1.30, space_after=12,
    )

    # Replace gray media box on right with clean navy stage + iPhone Detail mockup
    pic_gray9 = find_shape_by_name(s8, "Google Shape;161;p9")
    if pic_gray9:
        remove_shape(pic_gray9)
    add_box(s8, 11.20, 1.65, 8.00, 8.55, fill_rgb=RGBColor(0x0B, 0x22, 0x3D), line_rgb=C_GOLD, line_pt=2.0, rounded=True)
    add_picture_fit(s8, os.path.join(ASSETS, "iphone_detail.png"), 11.65, 1.80, 7.10, 8.25)
    add_slide_nav_pill(s8, 8, total, toc_slide, dark_bg=True)

    # =========================================================================
    # SLIDE 9: CODE - 3-TIER HYBRID AI ARCHITECTURE (Tpl 10)
    # =========================================================================
    s9 = slides[8]
    pic_gray10 = find_shape_by_name(s9, "Google Shape;178;p10")
    if pic_gray10:
        remove_shape(pic_gray10)
    add_box(s9, 0.78, 1.82, 7.86, 5.75, fill_rgb=C_WHITE, line_rgb=C_BORDER, line_pt=1.5, rounded=True)
    add_picture_fit(s9, os.path.join(ASSETS, "diagram_3tier_ai.png"), 0.85, 1.88, 7.72, 5.63)

    sp_c1_yel = find_shape_by_name(s9, "Google Shape;186;p10")
    sp_c1_yel.left, sp_c1_yel.top, sp_c1_yel.width, sp_c1_yel.height = Inches(1.02), Inches(8.12), Inches(7.40), Inches(1.40)
    set_text(
        sp_c1_yel,
        [
            ("Keamanan & Keandalan:", ""),
            ("API key via BuildConfig (0 hardcoded secret) | Timeout guard 14 dtk | Fallback offline 9 ms.", ""),
        ],
        size_pt=18, color=C_NAVY, line_spacing=1.24, space_after=4,
    )
    sp_c1_yel.text_frame.paragraphs[1].runs[0].font.bold = False

    sp_c1_t = find_shape_by_name(s9, "Google Shape;183;p10")
    sp_c1_t.left, sp_c1_t.top, sp_c1_t.width, sp_c1_t.height = Inches(10.05), Inches(1.62), Inches(9.10), Inches(1.05)
    set_text(sp_c1_t, "Code: 3-Tier Hybrid AI", size_pt=50, color=C_NAVY, bold=True)

    sp_c1_sub = find_shape_by_name(s9, "Google Shape;185;p10")
    sp_c1_sub.left, sp_c1_sub.top, sp_c1_sub.width, sp_c1_sub.height = Inches(10.05), Inches(2.75), Inches(9.00), Inches(0.48)
    set_text(sp_c1_sub, "Java 11 ExecutorService + LiveData + Kaggle ML + Gemini 3.5 Flash", size_pt=20, color=C_BLUE, bold=True)

    sp_c1_intro = find_shape_by_name(s9, "Google Shape;184;p10")
    sp_c1_intro.left, sp_c1_intro.top, sp_c1_intro.width, sp_c1_intro.height = Inches(10.05), Inches(3.38), Inches(8.95), Inches(1.85)
    set_text(
        sp_c1_intro,
        "Dirancang dengan arsitektur bertingkat agar pengguna tetap memperoleh analisis mood & alasan kuliner akurat dalam hitungan milidetik, baik saat online maupun tanpa koneksi internet.",
        size_pt=18.5, color=C_TEXT, line_spacing=1.28,
    )

    # Replace broken template narrow-tab numbered cards with crisp full-width native cards
    for rm_nm in [
        "Google Shape;179;p10", "Google Shape;180;p10",
        "Google Shape;190;p10", "Google Shape;193;p10",
        "Google Shape;188;p10", "Google Shape;189;p10",
        "Google Shape;191;p10", "Google Shape;192;p10",
    ]:
        rm_sh = find_shape_by_name(s9, rm_nm)
        if rm_sh:
            remove_shape(rm_sh)

    for idx_card, (cy, accent, hdr_txt, body_txt) in enumerate([
        (5.52, C_BLUE, "1   Tier 0 & Tier 1 On-Device (Offline-First)",
         "OfflineMoodLexicon mengenali negasi ('tidak pedas') < 3 ms; LocalTrainedMoodModel (152.6 KB JSON) mencapai Macro-F1 85.15% dalam 1.47 ms."),
        (7.72, C_ORANGE, "2   Tier 2 Live Gemini 3.5 Flash + Safety Guard",
         "Menjawab personal khas Surabaya dengan 6 alasan unik per POI, 3 follow-up chips, input suara, personal taste learning, dan ID-grounding guard."),
    ]):
        add_box(s9, 10.05, cy, 8.95, 1.94, fill_rgb=C_LIGHT, line_rgb=C_BORDER, line_pt=1.4, rounded=True)
        hdr = add_box(s9, 10.05, cy, 8.95, 0.56, fill_rgb=accent, line_rgb=None, rounded=True)
        hdr.adjustments[0] = 0.20
        set_text(hdr, hdr_txt, size_pt=19, color=C_WHITE, bold=True)
        hdr.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE
        add_textbox(s9, 10.22, cy + 0.66, 8.60, 1.18, body_txt, size_pt=16.5, color=C_TEXT, line_spacing=1.24)
    add_slide_nav_pill(s9, 9, total, toc_slide, dark_bg=False)

    # =========================================================================
    # SLIDE 10: CODE 2 - CONTEXTFUSIONSCORER & QA/QC (Tpl 11)
    # =========================================================================
    s10 = slides[9]
    sp_c2_t = find_shape_by_name(s10, "Google Shape;207;p11")
    sp_c2_t.left, sp_c2_t.top, sp_c2_t.width, sp_c2_t.height = Inches(1.20), Inches(1.98), Inches(17.60), Inches(0.95)
    set_text(sp_c2_t, "Code 2: ContextFusionScorer & Validasi QA/QC", size_pt=46, color=C_NAVY, bold=True, align=PP_ALIGN.CENTER)

    # Replace 3 exact gray placeholders with our 3 crisp 300-DPI charts
    for gray_nm, img_nm, bx in [
        ("Google Shape;204;p11", "chart_context_fusion.png", 1.15),
        ("Google Shape;205;p11", "chart_ai_evals.png", 7.25),
        ("Google Shape;206;p11", "chart_qa_gate.png", 13.35),
    ]:
        gsh = find_shape_by_name(s10, gray_nm)
        if gsh:
            remove_shape(gsh)
        slide_pic = s10.shapes.add_picture(
            os.path.join(ASSETS, img_nm), Inches(bx), Inches(3.38), width=Inches(5.51), height=Inches(3.17)
        )

    for sh_nm, lines in [
        ("Google Shape;208;p11", [
            ("Rumus Deterministik (0 - 100):", ""),
            ("S_total = 0.40 Mood + 0.25 Cuaca + 0.15 Cahaya + 0.20 Jarak. Mendukung penalti otomatis untuk filter budget ketat agar rekomendasi selalu relevan.", ""),
        ]),
        ("Google Shape;209;p11", [
            ("Evaluasi AI & Parity Terverifikasi:", ""),
            ("Model Kaggle identik 10/10 di Java 11 (delta 0.000005), 60 uji sintetis lolos, dan 7/7 trace Live Gemini lulus validasi ID-grounding.", ""),
        ]),
        ("Google Shape;210;p11", [
            ("Release Gate Siap Demo Kelas:", ""),
            ("11/11 skrip QA lulus, audit statis 43 file Java nihil pelanggaran sensor/HTTPS, serta 0 crash atau ANR saat dijalankan di Android emulator.", ""),
        ]),
    ]:
        sh = find_shape_by_name(s10, sh_nm)
        sh.top = Inches(6.78)
        sh.height = Inches(2.55)
        set_text(sh, lines, size_pt=17.5, color=C_TEXT, line_spacing=1.25, space_after=6)
        sh.text_frame.paragraphs[1].runs[0].font.bold = False
    add_slide_nav_pill(s10, 10, total, toc_slide, dark_bg=True)

    # =========================================================================
    # SLIDE 11: UI/UX DESIGN SYSTEM & DUAL THEME (Tpl 12)
    # =========================================================================
    s11 = slides[10]
    sp_ux_t = find_shape_by_name(s11, "Google Shape;228;p12")
    sp_ux_t.left, sp_ux_t.top, sp_ux_t.width, sp_ux_t.height = Inches(1.30), Inches(2.22), Inches(8.60), Inches(0.85)
    set_text(sp_ux_t, "UI/UX & Design System", size_pt=46, color=C_NAVY, bold=True, align=PP_ALIGN.LEFT)

    sp_ux_desc = find_shape_by_name(s11, "Google Shape;232;p12")
    sp_ux_desc.left, sp_ux_desc.top, sp_ux_desc.width, sp_ux_desc.height = Inches(1.30), Inches(3.15), Inches(8.45), Inches(2.25)
    set_text(
        sp_ux_desc,
        [
            ("Material Design 3 Native (XML Views): ", "Dirancang hangat dengan aksen kuliner Terracotta (#D95D39) & Emerald (#1F7A63) yang kontras tinggi."),
            ("Adaptif Sensor Cahaya: ", "Berpindah mulus antara Light Mode & Dark Mode mengikuti intensitas Lux sekitar."),
        ],
        size_pt=19, color=C_TEXT, line_spacing=1.28, space_after=10,
    )

    # Dual-theme iPhone mockup pair cleanly inside top-right white card
    add_picture_fit(s11, os.path.join(ASSETS, "dual_theme_pair.png"), 10.10, 2.08, 8.70, 3.52)

    for sh_nm, px, title_txt in [
        ("Google Shape;229;p12", 1.78, "Dual-Theme Lux"),
        ("Google Shape;230;p12", 7.96, "Interaktif & Personal"),
        ("Google Shape;231;p12", 13.98, "Alur 3 Ketukan"),
    ]:
        sh = find_shape_by_name(s11, sh_nm)
        sh.left = Inches(px)
        sh.top = Inches(6.72)
        sh.width = Inches(4.09)
        sh.height = Inches(0.56)
        set_text(sh, title_txt, size_pt=23, color=C_NAVY, bold=True, align=PP_ALIGN.CENTER)
        sh.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE

    for sh_nm, body_txt in [
        ("Google Shape;233;p12", "Hysteresis sensor cahaya (<10 Lux Dark, >80 Lux Light, 10-80 Lux deadband) menjaga kenyamanan mata siang maupun malam tanpa layar berkedip."),
        ("Google Shape;234;p12", "Dukungan input suara mikrofon, 5 emoji mood cepat, follow-up chips, Mood Insight di Tab Favorit, serta pembelajaran selera otomatis."),
        ("Google Shape;235;p12", "Navigasi 5 tab intuitif (AI, Map, Sensor, Favorit, Profil) mempersingkat perjalanan dari bingung makan hingga navigasi rute aktif."),
    ]:
        sh = find_shape_by_name(s11, sh_nm)
        sh.top = Inches(7.58)
        sh.height = Inches(2.05)
        set_text(sh, body_txt, size_pt=16.5, color=C_TEXT, line_spacing=1.26, align=PP_ALIGN.LEFT)
    add_slide_nav_pill(s11, 11, total, toc_slide, dark_bg=True)

    # =========================================================================
    # SLIDE 12: UI/UX PROTOTYPE FLOW - 5 IPHONE SHOWCASE (Tpl 14)
    # =========================================================================
    s12 = slides[11]
    # Remove tiny leftover arrow icon in template slide 14 if present
    pic_arr14 = find_shape_by_name(s12, "Google Shape;301;p15")
    if pic_arr14:
        remove_shape(pic_arr14)

    add_textbox(
        s12, 0.85, 1.88, 18.30, 0.78,
        "Prototype & Wireframe Alur Aplikasi SANTAP (iPhone Showcase)",
        size_pt=42, color=C_NAVY, bold=True, align=PP_ALIGN.CENTER,
    )
    add_textbox(
        s12, 0.85, 2.66, 18.30, 0.45,
        "Tangkapan layar aktual SANTAP Android Native yang dikemas dalam prototype iPhone dari Splash hingga Mood Insight",
        size_pt=19, color=C_BLUE, bold=False, align=PP_ALIGN.CENTER,
    )
    add_picture_fit(s12, os.path.join(ASSETS, "ux_5phones_flow.png"), 0.55, 3.18, 18.90, 6.95)
    add_slide_nav_pill(s12, 12, total, toc_slide, dark_bg=False)

    # =========================================================================
    # SLIDE 13: DEMO FUNGSI - SKENARIO LIVE DEMO 4 LANGKAH (Tpl 13)
    # =========================================================================
    s13 = slides[12]
    sp_d_t = find_shape_by_name(s13, "Google Shape;256;p13")
    sp_d_t.left, sp_d_t.top, sp_d_t.width, sp_d_t.height = Inches(1.10), Inches(2.08), Inches(9.80), Inches(0.85)
    set_text(sp_d_t, "Demo Fungsi: Alur Live Demo", size_pt=44, color=C_NAVY, bold=True)

    sp_d_sub = find_shape_by_name(s13, "Google Shape;259;p13")
    sp_d_sub.left, sp_d_sub.top, sp_d_sub.width, sp_d_sub.height = Inches(1.10), Inches(3.00), Inches(9.60), Inches(0.45)
    set_text(sp_d_sub, "4 Aksi Sensor Nyata + Cadangan Mode Offline 9 ms", size_pt=20, color=C_BLUE, bold=True)

    sp_d_b = find_shape_by_name(s13, "Google Shape;258;p13")
    sp_d_b.left, sp_d_b.top, sp_d_b.width, sp_d_b.height = Inches(1.10), Inches(3.58), Inches(9.55), Inches(1.85)
    set_text(
        sp_d_b,
        "Seluruh fitur didemokan langsung pada perangkat Android menggunakan APK v1.0-demo (8.74 MB). Apabila jaringan ruang kelas terganggu, mesin Offline Lexicon & model Kaggle otomatis mengambil alih tanpa error.",
        size_pt=18.5, color=C_TEXT, line_spacing=1.28,
    )

    # Replace top-right gray media box with sleek hero showcase
    pic_gray13 = find_shape_by_name(s13, "Google Shape;254;p13")
    if pic_gray13:
        remove_shape(pic_gray13)
    add_box(s13, 11.15, 2.08, 7.80, 3.45, fill_rgb=RGBColor(0x0E, 0x24, 0x3D), line_rgb=C_GOLD, line_pt=1.8, rounded=True)
    add_picture_fit(s13, os.path.join(ASSETS, "hero_3phones_cover.png"), 11.35, 2.16, 7.40, 3.30)

    sp_d_sh = find_shape_by_name(s13, "Google Shape;257;p13")
    sp_d_sh.left, sp_d_sh.top, sp_d_sh.width, sp_d_sh.height = Inches(7.05), Inches(6.14), Inches(5.90), Inches(0.50)
    set_text(sp_d_sh, "Alur Presentasi Live (3 - 4 Menit)", size_pt=24, color=C_NAVY, bold=True, align=PP_ALIGN.CENTER)

    # Fix step numbers 1, 2, 3, 4 with high-contrast Navy circles + Gold digits & clean alignment
    steps_demo = [
        ("Google Shape;261;p13", "Google Shape;260;p13", 1.06, 1.62, "1", "Splash & Auto-Init (Faqih): ", "Buka SANTAP, GPS & cuaca Open-Meteo aktif otomatis di onResume()."),
        ("Google Shape;263;p13", "Google Shape;262;p13", 5.82, 6.38, "2", "AI Mood & Shake (Rayhan): ", "Input mood/suara ke Gemini 3.5 Flash lalu kocok HP untuk acak ulang Top-6."),
        ("Google Shape;265;p13", "Google Shape;264;p13", 10.65, 11.21, "3", "4 Sensor Live (Ni'mah): ", "Tutup sensor cahaya (Dark Mode) dan verifikasi Lux, GPS, Accel, Kompas."),
        ("Google Shape;267;p13", "Google Shape;266;p13", 15.46, 16.02, "4", "Peta & Favorit (Faqih): ", "Filter 36 POI, cek Dual-Mode ETA, putar HP untuk kompas & Mood Insight."),
    ]
    for num_nm, body_nm, nx, bx, digit, lead, desc in steps_demo:
        nsh = find_shape_by_name(s13, num_nm)
        if nsh:
            remove_shape(nsh)
        circ = s13.shapes.add_shape(MSO_SHAPE.OVAL, Inches(nx), Inches(7.66), Inches(0.46), Inches(0.46))
        circ.fill.solid()
        circ.fill.fore_color.rgb = C_NAVY
        circ.line.fill.background()
        set_text(circ, digit, size_pt=19, color=C_GOLD, bold=True, align=PP_ALIGN.CENTER)
        circ.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE

        bsh = find_shape_by_name(s13, body_nm)
        if bsh:
            bsh.left = Inches(bx)
            bsh.top = Inches(7.56)
            bsh.height = Inches(1.72)
            bsh.width = Inches(2.96)
            set_text(bsh, [(lead, desc)], size_pt=14.8, color=C_TEXT, line_spacing=1.22)
    add_slide_nav_pill(s13, 13, total, toc_slide, dark_bg=True)

    # =========================================================================
    # SLIDE 14: DEMO PRODUCT VIDEO - HYPERFRAMES MP4 (Tpl 15)
    # =========================================================================
    s14 = slides[13]
    add_textbox(
        s14, 0.85, 1.38, 14.00, 0.72,
        "Demo Product Video: SANTAP Showcase",
        size_pt=42, color=C_NAVY, bold=True,
    )
    badge14 = add_box(s14, 15.10, 1.48, 4.05, 0.54, fill_rgb=C_NAVY, line_rgb=C_GOLD, line_pt=1.5, rounded=True)
    badge14.adjustments[0] = 0.45
    set_text(badge14, "HYPERFRAMES · 1080p · 26 DETIK", size_pt=15.5, color=C_GOLD, bold=True, align=PP_ALIGN.CENTER)
    badge14.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE

    # Sleek cinema bezel around embedded 16:9 video (exact 16:9 = 12.48 x 7.02 in)
    add_box(s14, 3.60, 2.22, 12.80, 7.26, fill_rgb=RGBColor(0x0B, 0x19, 0x2C), line_rgb=C_GOLD, line_pt=2.5, rounded=True)
    if os.path.exists(VIDEO_PATH) and os.path.exists(POSTER_PATH):
        s14.shapes.add_movie(
            VIDEO_PATH,
            Inches(3.76), Inches(2.34), Inches(12.48), Inches(7.02),
            poster_frame_image=POSTER_PATH,
            mime_type="video/mp4",
        )
    elif os.path.exists(POSTER_PATH):
        add_picture_fit(s14, POSTER_PATH, 3.76, 2.34, 12.48, 7.02)

    chapters = [
        ("00s", "Hook & Brand", C_NAVY),
        ("05s", "Live Gemini AI", C_ORANGE),
        ("10s", "4 Sensors & Shake", C_BLUE),
        ("16s", "Peta 36 POI & ETA", C_GREEN),
        ("21s", "QA Gate & Penutup", C_NAVY),
    ]
    cx = 0.90
    for ts, lbl, col in chapters:
        ch_box = add_box(s14, cx, 9.70, 3.12, 0.44, fill_rgb=col, rounded=True)
        ch_box.adjustments[0] = 0.42
        set_text(ch_box, f"{ts}  |  {lbl}", size_pt=13.5, color=C_WHITE, bold=True, align=PP_ALIGN.CENTER)
        ch_box.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE
        cx += 3.28
    add_slide_nav_pill(s14, 14, total, toc_slide, dark_bg=False)

    # =========================================================================
    # SLIDE 15: KESIMPULAN & TERIMA KASIH (Tpl 17)
    # =========================================================================
    s15 = slides[14]
    add_picture_fit(s15, LOGO_PATH, 9.22, 1.38, 1.56, 1.56)

    sp_thx = find_shape_by_name(s15, "Google Shape;341;p19")
    sp_thx.left, sp_thx.top, sp_thx.width, sp_thx.height = Inches(3.00), Inches(3.06), Inches(14.00), Inches(1.45)
    set_text(sp_thx, "TERIMA KASIH", size_pt=82, color=C_WHITE, bold=True, align=PP_ALIGN.CENTER)

    pic_yel17 = find_shape_by_name(s15, "Google Shape;339;p19")
    if pic_yel17:
        pic_yel17.left, pic_yel17.top, pic_yel17.width, pic_yel17.height = Inches(5.80), Inches(4.74), Inches(8.40), Inches(0.68)
    sp_grp = find_shape_by_name(s15, "Google Shape;342;p19")
    sp_grp.left, sp_grp.top, sp_grp.width, sp_grp.height = Inches(5.85), Inches(4.80), Inches(8.30), Inches(0.54)
    set_text(sp_grp, "SANTAP  |  Final Project Pemrograman Mobile ITS 2026", size_pt=22, color=C_NAVY, bold=True, align=PP_ALIGN.CENTER)

    members = [
        ("M. Faqih Ridho", "NRP 5027241123", "Lead · UI/UX + Peta, Favorit & Profil", C_GOLD),
        ("Rayhan Agnan Kusuma", "NRP 502724101", "PIC Fitur 1 · 3-Tier Hybrid AI & QA", C_ORANGE),
        ("Ni'mah Fauziyyah Atok", "NRP 502724102", "PIC Fitur 3 · 4 Hardware Sensors", C_GREEN),
    ]
    mx = 1.60
    for name, nrp, role, accent in members:
        add_box(s15, mx, 5.92, 5.25, 2.08, fill_rgb=RGBColor(0x0E, 0x26, 0x42), line_rgb=accent, line_pt=2.2, rounded=True)
        add_textbox(s15, mx + 0.25, 6.12, 4.75, 0.55, name, size_pt=23, color=C_WHITE, bold=True, align=PP_ALIGN.CENTER)
        add_textbox(s15, mx + 0.25, 6.70, 4.75, 0.42, nrp, size_pt=17, color=accent, bold=True, align=PP_ALIGN.CENTER)
        add_textbox(s15, mx + 0.25, 7.18, 4.75, 0.65, role, size_pt=16, color=C_SOFT_WHITE, bold=False, align=PP_ALIGN.CENTER)
        mx += 5.75

    sum_bar = add_box(s15, 2.00, 8.46, 16.00, 0.72, fill_rgb=RGBColor(0x09, 0x1B, 0x30), line_rgb=C_BORDER, line_pt=1.2, rounded=True)
    sum_bar.adjustments[0] = 0.45
    set_text(
        sum_bar,
        "4 Hardware Sensors  |  Kaggle ML 85.15% F1 + Live Gemini 3.5 Flash  |  11/11 QA Gate PASS  |  Offline Demo Ready",
        size_pt=18, color=C_GOLD, bold=True, align=PP_ALIGN.CENTER,
    )
    sum_bar.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE
    add_slide_nav_pill(s15, 15, total, toc_slide, dark_bg=True)

    prs.save(OUT_PATH)
    print(f"SAVED REVISED PRESENTATION: {OUT_PATH} ({total} slides)")


if __name__ == "__main__":
    build_deck()
