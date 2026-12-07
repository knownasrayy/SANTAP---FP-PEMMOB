# Accessibility Floor (Referensi `madebymustafa/design-taste` untuk Android)

## 1. Target Sentuh & Navigasi

- Target sentuh standar Android: **`48dp x 48dp`** (untuk kontrol padat seperti tombol rotasi peta, minimal `36-44dp` dengan celah antar tombol agar tidak salah tekan).
- Urutan fokus keyboard/Switch Access mengikuti alur baca visual dari atas ke bawah.
- Semua tombol ikon wajib memiliki `android:contentDescription` (XML) atau `contentDescription` (Compose) yang ringkas dan menjelaskan aksi (mis. `"Perbesar Peta"`, bukan `"Tombol"`).
- Ikon/gambar dekoratif yang sudah didampingi teks wajib diset `android:importantForAccessibility="no"` atau `contentDescription = null` agar TalkBack tidak membaca ganda.

## 2. Formulir & Umpan Balik Error

- Jangan mengandalkan `hint`/placeholder semata tanpa label tetap (gunakan `TextInputLayout` / `OutlinedTextField` berlabel).
- Tetapkan `inputType` & `imeOptions` tepat (`textEmailAddress`, `textPassword`, `actionSearch`, `actionSend`).
- Pesan error wajib terlihat sebagai teks + ikon (bukan perubahan warna border saja) dan menjelaskan cara memperbaiki masalah.

## 3. Gerakan & Kognisi

- Hormati pengaturan sistem reduced motion / `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`.
- Hindari animasi berkedip cepat atau loop tanpa henti yang mengganggu baca teks.
- Pastikan layout tetap utuh tanpa terpotong saat pengguna menaikkan skala font Android ke 130%-200%.
