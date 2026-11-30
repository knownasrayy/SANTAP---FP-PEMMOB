# Outline Konsep Aplikasi: SANTAP (Sistem Analisis Tempat Makan Berdasarkan Atmosfer & Perasaan)

## 1. WHAT (Apa itu SANTAP?)
* **Definisi Produk:** Aplikasi pemetaan kuliner berbasis kecerdasan buatan (*AI-powered culinary map*) yang menganalisis kombinasi atmosfer lingkungan (cuaca dan waktu *real-time*) serta perasaan (*mood*) pengguna untuk merekomendasikan tempat makan terdekat yang paling sesuai.
* **Fitur Utama:**
  * **Context-Aware Auto Detection:** Deteksi otomatis kondisi cuaca (suhu, curah hujan, kelembapan) dan waktu makan pada koordinat GPS pengguna.
  * **Mood-to-Food AI Analyzer:** Penerjemah input perasaan pengguna (teks bebas atau emoji cepat) menjadi kriteria jenis hidangan dan suasana tempat.
  * **Dynamic Mood-Map:** Visualisasi peta interaktif dengan indikator warna penanda (*pin*) sesuai skor kecocokan kuliner.
  * **Weather-Smart Routing:** Rekomendasi rute dan filter fasilitas pendukung cuaca (area *indoor*, akses parkir dekat, atau opsi *takeaway*).

## 2. WHY (Mengapa Aplikasi Ini Dibutuhkan?)
* **Keterbatasan Aplikasi Peta Konvensional:** Platform peta yang ada hanya menyaring berdasarkan jarak, *rating*, dan kategori umum, tanpa mempertimbangkan faktor psikologis maupun kondisi lingkungan pengguna.
* **Decision Fatigue:** Pengguna sering menghabiskan waktu terlalu lama hanya untuk memutuskan tempat makan yang pas dengan kondisi saat itu.
* **Pengaruh Atmosfer & Emosi:** Perubahan cuaca (misalnya hujan deras atau panas terik) serta kondisi emosional (stres, lelah, ingin hemat) secara langsung memengaruhi selera makan dan kenyamanan tempat.

## 3. WHO (Siapa Target Penggunanya?)
* **Mahasiswa & Pekerja Muda:** Individu dengan mobilitas tinggi yang sering makan di luar dan membutuhkan keputusan cepat sesuai kondisi harian maupun anggaran.
* **Wisatawan & Pendatang:** Pengguna yang belum mengenal area sekitar dan ingin menemukan kuliner lokal yang paling cocok dengan suasana hati mereka.
* **Pelaku Usaha Kuliner (UMKM):** Pemilik kedai atau restoran lokal yang mendapat eksposur lebih relevan berdasarkan keunggulan suasana dan menu spesifik mereka.

## 4. WHERE (Di Mana Aplikasi Ini Diterapkan?)
* **Cakupan Geografis Awal:** Kawasan perkotaan padat aktivitas dengan keragaman kuliner tinggi (seperti area sekitar kampus, kawasan perkantoran, dan pusat kota).
* **Platform Akses:** Tersedia dalam bentuk aplikasi *mobile* (Android/iOS) dan *progressive web app* (PWA) berbasis layanan lokasi (GPS).

## 5. WHEN (Kapan Aplikasi Ini Digunakan?)
* **Waktu Makan Harian:** Menjelang jam sarapan, makan siang, makan malam, hingga pencarian kuliner tengah malam.
* **Perubahan Cuaca Mendadak:** Saat terjadi hujan deras, udara dingin, atau cuaca terik yang memicu kebutuhan makanan atau minuman tertentu.
* **Momen Emosional Spesifik:** Saat pengguna merasa lelah setelah beraktivitas, butuh *comfort food*, atau ingin berkumpul bersama teman.

## 6. HOW (Bagaimana Cara Kerja & Implementasinya?)
* **Alur Pengguna (*User Flow*):**
  1. Pengguna membuka aplikasi SANTAP dan mengizinkan akses lokasi GPS.
  2. Sistem menarik data cuaca terkini secara otomatis pada koordinat tersebut.
  3. Pengguna memilih perasaan (*mood*) melalui emoji cepat atau mengetikkan keinginan secara alami.
  4. AI menganalisis parameter cuaca, waktu, dan perasaan, lalu menampilkan daftar serta titik lokasi kuliner paling relevan di peta.
* **Arsitektur Teknis (Berbasis API Gratis):**
  * **Peta & Geolokasi:** Leaflet / MapLibre dengan peta dasar OpenStreetMap.
  * **Data Tempat Kuliner:** Geoapify Places API / Overpass API + database lokal PostgreSQL (PostGIS) untuk kueri spasial radius terdekat.
  * **Data Cuaca:** Open-Meteo API (*real-time* tanpa biaya).
  * **Mesin AI:** LLM API (Gemini / Groq) dan *vector similarity* untuk mencocokkan konteks atmosfer dan perasaan dengan deskripsi serta tag tempat makan.