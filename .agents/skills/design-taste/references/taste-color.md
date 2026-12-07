# Color Discipline & Contrast (Referensi `madebymustafa/design-taste` untuk Android)

## 1. Aturan 60-30-10

- **60% Neutral**: latar layar, permukaan kartu (`background`, `surface`, `surfaceVariant`), serta 3 jenjang teks (`primary`, `secondary`, `muted`). Pilih satu suhu warna konsisten (hangat untuk tema Warm Culinary).
- **30% Struktur**: hairline border, divider, container chip non-aktif menggunakan tint dari warna netral.
- **10% Aksen**: 1 warna aksen jenuh (`santap_primary`) khusus CTA utama, tab aktif, dan sorotan terpenting. Warna status (`score_high`, `score_mid`, `score_low`) hanya untuk semantik status, bukan hiasan.

## 2. Standar Kontras WCAG 2.2

| Elemen | Rasio Kontras Minimum |
|---|---|
| Teks normal (`< 18sp` atau `< 14sp bold`) | `4.5 : 1` |
| Teks besar (`>= 24sp` atau `>= 18.66sp bold`) | `3.0 : 1` |
| Ikon fungsional, border input, indikator fokus | `3.0 : 1` terhadap latar di sekitarnya |

- Jangan menurunkan kontras teks demi tampilan "minimalis/kalem"; lunakkan latar, bukan keterbacaan teks.
- Periksa kontras teks di atas tombol warna aksen: bila aksen terang (mis. kuning/oranye muda), gunakan teks gelap; bila aksen gelap/jenuh, pastikan putih mencapai `>= 4.5:1`.

## 3. Dark Mode & Keamanan Buta Warna

- **Dark mode (`values-night/` atau `darkColorScheme`)**: lakukan remap token semantik (latar tidak murni `#000000` kecuali AMOLED disengaja; hindari warna aksen neon terlalu jenuh yang silau di latar gelap) lalu verifikasi ulang rasio kontrasnya.
- **Color-blind safety**: jangan menyampaikan status hanya lewat warna merah vs hijau (mis. pin skor AI atau status sensor). Selalu dampingi dengan label teks, angka skor, atau ikon (`● Aktif`, persentase `88%`, kategori `Tinggi/Cukup`).
