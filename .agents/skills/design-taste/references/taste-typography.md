# Typography Craft (Referensi `madebymustafa/design-taste` untuk Android)

## 1. Pairing Keluarga Font (Maksimal 2 Keluarga)

Pilih maksimal dua keluarga font dengan kontras struktural yang jelas:

| Display / Heading | Body | Cocok Untuk |
|---|---|---|
| Serif hangat (Fraunces, Newsreader, Playfair) | Sans netral (Plus Jakarta Sans, DM Sans) | Editorial, kuliner hangat, premium tenang |
| Grotesk tegas (Bricolage, Archivo, Outfit) | Keluarga sama bobot 400 | Modern, ramah, energik |
| Sans netral (Roboto / system sans) | Sama, dibedakan lewat ukuran & tracking | Utility UI, dashboard |
| Monospace (JetBrains Mono / `fontFeatureSettings="tnum"`) | Sans body | Angka telemetri sensor, koordinat GPS, skor % |

- Tiga keluarga font = visual berantakan. Satu sans datar tanpa kontras skala/bobot = terasa seperti template.
- Gunakan monospace atau angka tabular (`tnum`) khusus label/nilai numerik real-time (mis. `300.0 Lux`, `330°`, `92%`) agar teks tidak bergeser horizontal saat nilai berubah.

## 2. Skala Tipografi Android (`sp`)

- **Display / Hero header**: `28 sp` / `24 sp` (`lineHeight` 1.1x-1.2x, tracking `-0.01em` s.d. `-0.02em`).
- **UI Scale (layar produk & dashboard)**: `12 / 14 / 15 / 16 / 18 / 20 / 24 sp`.
- **Batas keterbacaan**:
  - Body utama: `14 sp` - `16 sp`, `lineHeight` `20 sp` - `24 sp` (kelipatan `4dp/sp` baseline).
  - Metadata / caption / chip: minimal `12 sp` (hindari `< 11 sp`), beri `letterSpacing` `+0.02em` s.d. `+0.06em` agar tetap tajam.
  - Label uppercase kecil: `letterSpacing` `0.08em` - `0.12em`.
- **Bobot huruf**: maksimal 3 bobot dalam satu layar (mis. `400` body, `500`/`600` penekanan, `700` heading).

## 3. Panjang Baris, Ritme & Pemetaan Android

- **XML Views**: gunakan `TextAppearance` / `style`, satuan `sp`, `android:lineSpacingMultiplier` atau `app:lineHeight` kelipatan `4sp`, serta `android:maxLines` + `android:ellipsize="end"` pada kartu dinamis agar tidak membentuk blok 6+ baris.
- **Jetpack Compose**: definisikan `Typography` terpusat dengan `fontFeatureSettings = "tnum"` untuk angka sensor/skor dan hindari `TextUnit` mentah berulang di tiap composable.
- **Hindari rata kanan-kiri (`justify`)** di layar ponsel sempit karena menciptakan celah antar kata yang buruk; gunakan rata kiri (`start`).
- **Jangan gunakan fake bold/italic** jika keluarga font menyediakan berkas bobot asli (`res/font/`).

## 4. Checklist Audit Tipografi

- [ ] Tidak lebih dari 2 keluarga font dan 3 bobot aktif pada satu layar.
- [ ] Judul berbeda jelas dari body (minimal selisih `4-6 sp` serta perbedaan bobot).
- [ ] Tidak ada teks di bawah `11 sp`.
- [ ] Tidak ada paragraf > 4 baris di dalam kartu ringkas.
- [ ] Angka dinamis sensor/kompas/jarak stabil lebarnya (tabular/terformat rapi).
