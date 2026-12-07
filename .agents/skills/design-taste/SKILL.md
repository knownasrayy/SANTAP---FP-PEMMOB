---
name: design-taste
description: >-
  Panduan tipografi, spacing, warna, token desain, dan hierarki visual anti-slop
  untuk antarmuka Android (XML Material 3 & Jetpack Compose), diadaptasi dari
  madebymustafa/design-taste. Gunakan saat merancang tema, menyempurnakan hierarki
  visual, meninjau estetika layar, atau mengaudit konsistensi token desain.
---

# Design Taste (Android Edition)

> Sumber referensi: `https://github.com/madebymustafa/design-taste` (`design-taste`, `taste-typography`, `taste-design-system`, `taste-color`, `taste-accessibility`).
> Aturan bersifat kontekstual: baca brief dan sistem desain proyek (mis. **SANTAP Warm Culinary**) terlebih dahulu sebelum memilih arah visual.

## 0. Read the Room Before Designing

Sebelum menulis XML layout, theme, atau Composable, tentukan satu kalimat **design read** berdasarkan:
1. **Jenis layar**: dashboard sensor, layar rekomendasi AI, peta interaktif, detail tempat, daftar favorit, atau pengaturan.
2. **Karakter brand aktif**: SANTAP menggunakan tema **Warm Culinary** (hangat, ramah, bersih, kontras tinggi di luar ruangan) dengan navigasi 5-tab. Pertahankan identitas brand yang sudah ada kecuali user meminta rebranding penuh.
3. **Audiens & konteks pakai**: penggunaan satu tangan di layar ponsel, keterbacaan di bawah sinar matahari maupun mode malam redup (`TYPE_LIGHT`).

## 1. The Never List (Anti-Slop Android Defaults)

Hindari pola generik yang membuat UI terasa seperti template otomatis:
- Gradien ungu-indigo default untuk semua header/CTA tanpa alasan brand.
- Menggunakan emoji mentah sebagai pengganti ikon vektor fungsional pada tombol/navigasi (kecuali elemen mood picker yang memang disepakati SSOT).
- Kartu bersarang berlapis (`Card` di dalam `Card` di dalam `Card`) dan elevasi bayangan berat di mana-mana.
- Menggunakan 1 ukuran huruf dan 1 bobot huruf yang sama rata tanpa kontras hierarki.
- Radius sudut seragam berlebihan di seluruh elemen atau memakai warna mentah hex langsung di layout alih-alih token semantik (`@color/santap_*` atau `MaterialTheme.colorScheme`).
- Lebih dari 1 warna aksen dominan dalam satu viewport hingga fokus aksi utama kabur.

## 2. Tipografi & Hierarki Visual (Android `sp` Scale)

Spend quality budget pertama kali di tipografi. Detail lengkap ada di [references/taste-typography.md](./references/taste-typography.md).
- **Maksimal 2 keluarga font** dengan kontras peran yang jelas (mis. display/heading berkarakter + body sans bersih, serta monospace opsional khusus angka telemetri sensor/koordinat `tabularNums`).
- **Skala UI Android (`sp`)**: `12 / 14 / 16 / 20 / 24 / 28 sp` (hindari teks di bawah `11 sp`; body utama minimal `14 sp` dengan `lineHeight` 1.4x-1.6x).
- **Maksimal 3 bobot huruf per layar** (`Regular 400`, `Medium 500` atau `SemiBold 600`, `Bold 700`).
- **Satu ukuran heading utama per bagian**: hindari 5-6 ukuran font berbeda dalam satu viewport.
- **Panjang paragraf**: jaga salinan dalam kartu ringkas (ideal 2-3 baris; hindari blok paragraf 6+ baris di dalam kartu).

## 3. Spacing, Grid & Kedalaman Permukaan (`dp` Scale)

Detail arsitektur token 3-tier ada di [references/taste-design-system.md](./references/taste-design-system.md).
- **Baseline grid `4dp` / `8dp`**: gunakan skala ketat `4 / 8 / 12 / 16 / 24 / 32 / 48 dp`. Hindari nilai ganjil acak (`5dp`, `7dp`, `10dp`, `14dp`) kecuali ada kompensasi optik yang terdokumentasi.
- **Kedalaman dari struktur, bukan shadow berat**: gunakan batas hairline (`1dp` dengan warna border lembut), permukaan tonal (`surface` vs `surfaceVariant`/`background`), dan maksimal **3 tingkat elevasi** (`flat 0dp`, `raised 1-2dp`, `floating 4-6dp`).
- **Ritme tata letak**: variasikan ritme antar bagian (header ringkas, strip aksi cepat, daftar terindeks) daripada menumpuk grid kartu identik terus-menerus.

## 4. Disiplin Warna (60-30-10 & WCAG 2.2)

Detail konstruksi ramp warna dan dark mode ada di [references/taste-color.md](./references/taste-color.md).
- **60% neutral** (latar, permukaan kartu, teks), **30% struktur** (border, divider, tonal container), **10% aksen** (1 warna aksen utama untuk CTA/state aktif; warna status hijau/kuning/merah hanya untuk indikator status, bukan dekorasi).
- **Kontras minimum**: teks normal `>= 4.5:1`, teks besar (`>= 18.66sp bold` atau `>= 24sp`) dan komponen UI/ikon `>= 3:1`.
- **Dark mode**: ganti pemetaan token semantik (`values-night/colors.xml` atau `darkColorScheme`), jangan menempel warna hardcoded berbeda di tiap view.
- **Aman buta warna**: jangan mengandalkan warna merah/hijau saja tanpa ikon, bentuk, atau label teks.

## 5. Aksesibilitas Dasar (Android Floor)

Detail penuh ada di [references/taste-accessibility.md](./references/taste-accessibility.md).
- Target sentuh minimum Android: **`48dp x 48dp`** (minimal absolut `36-44dp` dengan jarak aman untuk kontrol peta kompak).
- Semua tombol ikon wajib memiliki `android:contentDescription` (XML) atau `contentDescription` (Compose); elemen dekoratif memakai `importantForAccessibility="no"` / `contentDescription = null`.
- Hormati skala font sistem (`sp`, bukan `dp` untuk teks) dan `ANIMATOR_DURATION_SCALE` / reduced motion.

## 6. Pre-Flight Checklist Sebelum Selesai

Periksa layar/komponen sebelum dinyatakan selesai:
- [ ] Seluruh warna dan jarak memakai token semantik (tidak ada hex/spacing acak di luar skala `4dp`).
- [ ] Hierarki judul, subjudul, body, dan metadata terbaca sekilas dalam < 2 detik.
- [ ] Warna aksen tidak muncul berlebihan (> 4 area per viewport) sehingga CTA utama tetap jelas.
- [ ] Kontras teks normal `>= 4.5:1` di mode Terang maupun Gelap (`values-night`).
- [ ] Target sentuh nyaman untuk ibu jari dan semua kontrol ikon memiliki deskripsi TalkBack.
- [ ] Tidak ada kartu bersarang berlebihan atau teks meluber saat font sistem diperbesar.

## Referensi Pendalaman
- [Typography Craft](./references/taste-typography.md)
- [3-Tier Design System & Tokens](./references/taste-design-system.md)
- [Color Discipline & Contrast](./references/taste-color.md)
- [Accessibility Floor](./references/taste-accessibility.md)
