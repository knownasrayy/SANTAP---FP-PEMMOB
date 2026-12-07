# Kaidah UX, Tata Letak & Keterbacaan Antarmuka Android (Referensi `better-design`)

> Panduan lokal untuk review & perancangan UX/UI Android saat Better Design MCP belum tersambung. Jika Better Design MCP aktif, prioritaskan hasil tool MCP (`get-ui-principle`, `get-ux-principle`, `get-review-rules`, `check-comprehension`).

## 1. Keterbacaan & Pemindaian Cepat (Comprehension & Scannability)

- **Aturan 3 detik**: pengguna harus langsung memahami (a) di layar mana mereka berada, (b) informasi paling penting saat ini, dan (c) aksi utama apa yang dapat ditekan.
- **Satu aksi primer per layar / kartu**: bedakan jelas tombol primer (solid accent), sekunder (outlined/tonal), dan tersier (text button). Hindari dua tombol dengan bobot visual sama berdampingan yang membingungkan pilihan.
- **Informasi kontekstual progresif**: tampilkan data ringkas di kartu daftar (nama tempat, skor kecocokan, jarak, 1-2 baris alasan), pindahkan detail panjang (deskripsi penuh, kompas arah, ulasan, semua fasilitas) ke layar Detail atau Bottom Sheet.
- **Bahasa jelas & berorientasi tindakan**: pakai label tombol spesifik (`"Analisis Mood"`, `"Buka Rute"`, `"Reset Filter"`) daripada label samar (`"OK"`, `"Kirim"`, `"Lanjut"`).

## 2. Tata Letak & Ergonomi Layar Ponsel

- **Zona jangkauan ibu jari**: letakkan navigasi utama (`BottomNavigationView` / `NavigationBar`) dan CTA yang paling sering ditekan di area bawah atau mudah dijangkau satu tangan; letakkan filter/pencarian dan ringkasan konteks di bagian atas.
- **Pengelompokan kedekatan (Law of Proximity)**: jarak di dalam satu kelompok konten (`4-8dp`) harus lebih rapat dibandingkan jarak antar kelompok berbeda (`16-24dp`) agar mata tidak perlu garis pemisah berlebihan.
- **Margin tepi konsisten**: gunakan horizontal padding konsisten (`16dp` standar ponsel, `12dp` untuk peta/panel kompak) dan hindari elemen menempel ke tepi layar atau tertutup system bar (`fitsSystemWindows` / window insets).
- **Hindari kepadatan horizontal berlebih**: maksimal 2 kolom kartu untuk dashboard sensor di layar portrait; gunakan `HorizontalScrollView` / `LazyRow` untuk barisan chip filter agar teks chip tidak terpotong.

## 3. Alur Interaksi, Formulir & State Sistem

Setiap layar dan komponen data wajib memikirkan 5 state utama:
1. **Default / Populated**: data tampil dengan hierarki jelas, tanpa teks tumpang tindih.
2. **Loading**: berikan indikator progres non-blocking atau placeholder skeleton, serta cegah double-submit saat request API berjalan.
3. **Empty State**: jelaskan mengapa kosong (mis. belum ada favorit atau filter radius terlalu sempit) dan sediakan 1 tombol aksi pemulihan (mis. `"Perluas Radius ke 3 km"`).
4. **Error & Offline Fallback**: tampilkan status jujur tanpa menyalahkan pengguna (mis. `"Mode Offline: menggunakan cuaca tersimpan / AI lokal"`), tanpa memblokir fitur utama yang tetap bekerja offline.
5. **Confirmation & Undo**: aksi destruktif (logout, hapus pin/riwayat) memerlukan konfirmasi singkat atau `Snackbar` dengan aksi batal.

## 4. Navigasi & Ketahanan State

- Mengetuk ulang tab aktif pada navigasi bawah tidak boleh menghapus input pengguna atau mereset posisi scroll/peta secara paksa.
- Formulir wajib mempertahankan input saat rotasi layar atau perpindahan sementara, memvalidasi saat submit (bukan menampilkan error merah sebelum pengguna mulai mengetik), dan otomatis menutup keyboard atau fokus ke field berikutnya dengan `imeOptions` tepat.
- Permintaan izin sistem (GPS/lokasi) harus kontekstual dan tidak menembak dialog berulang secara agresif jika pengguna sudah menolak.

## 5. Checklist Review UX & Keterbacaan Sebelum Selesai

- [ ] Aksi primer pada layar langsung terlihat tanpa perlu scroll panjang atau menebak.
- [ ] Jarak dalam grup < jarak antar grup, dan margin tepi konsisten di seluruh layar.
- [ ] Semua 5 state (populated, loading, empty, error/offline, feedback sukses) tertangani rapi.
- [ ] Tidak ada teks penting terpotong (`ellipsis` ekstrem) pada ukuran layar `360dp` maupun font besar.
- [ ] Label tombol dan pesan status memakai bahasa alami yang mudah dimengerti pengguna akhir.
