# 3-Tier Design System & Tokens (Referensi `madebymustafa/design-taste` untuk Android)

## 1. Arsitektur Token 3 Lapisan

Selalu pisahkan token menjadi 3 lapisan agar tema terang/gelap dan perubahan visual tidak merusak komponen:

1. **Primitive tokens**: nilai mentah tanpa makna UI (mis. `warm_orange_600`, `ink_900`, `space_16`, `radius_12`).
2. **Semantic tokens**: peran/makna di antarmuka (mis. `santap_background`, `santap_surface`, `santap_primary`, `santap_text_primary`, `santap_text_muted`, `santap_border`). Layar dan komponen hanya mengonsumsi token semantik.
3. **Component tokens / Styles**: alias khusus komponen (mis. `Theme.SANTAP.Card`, `Theme.SANTAP.ChipFilter`, button corner radius, input stroke width).

Aturan utama: **Komponen -> Semantik -> Primitif -> Nilai mentah**. Melewati lapisan semantik membuat mode malam dan refactoring rapuh.

## 2. Skala Referensi Tetap (Android `dp`)

- **Spacing**: `4 / 8 / 12 / 16 / 24 / 32 / 48 / 64 dp`. Celah di bawah `4dp` hanya untuk hairline border (`1dp`) atau koreksi optik terdokumentasi.
- **Radius sudut**: batasi menjadi 3-4 tingkat (`radius_sm = 8dp`, `radius_md = 12-14dp`, `radius_lg = 18-20dp`, `radius_pill = 999dp`).
- **Elevasi**: maksimal 3 tingkat:
  - `Flat (0dp)`: kartu di dalam permukaan dengan stroke `1dp` atau perbedaan tonal.
  - `Raised (2dp)`: panel kontrol peta, bar pencarian, header mengambang ringan.
  - `Floating (4-6dp)`: FAB, bottom sheet, dialog.

## 3. Audit Inventaris Sebelum Refactor

Saat mengaudit desain proyek yang sudah berjalan, lakukan inventaris terlebih dahulu sebelum mengubah kode:
1. Daftar semua nilai warna hex mentah yang muncul langsung di layout/kode di luar `colors.xml` / `Color.kt`.
2. Tandai margin/padding yang keluar dari kelipatan `4dp`.
3. Hitung jumlah variasi ukuran font dan corner radius per layar.
4. Pastikan setiap komponen interaktif memiliki matriks state lengkap: `default`, `pressed`, `focused`, `disabled`, `loading`, dan `error`.

## 4. Checklist Audit Sistem Desain

- [ ] Tidak ada komponen/layout yang menulis warna hex mentah langsung.
- [ ] Tidak ada spacing di luar skala `4dp` tanpa alasan optik yang jelas.
- [ ] Elevasi tidak melebihi 3 tingkat.
- [ ] Komponen dengan fungsi sama tidak memiliki 2 gaya visual yang bertabrakan.
