# Task README — PIC Fitur 3: Dashboard Sensor & Atmosfer (SANTAP)

> **Panduan Eksekusi Tugas Pribadi** — Disusun berdasarkan [SANTAP_SSOT.md](SANTAP_SSOT.md) (`SANTAP-SSOT-v1.4`) dan diaudit terhadap kondisi kode saat ini.

---

## 1. Identitas & Ringkasan Peran

| Atribut | Detail |
|---|---|
| **Nama / NRP** | **Ni'mah Fauziyyah Atok** (`502724102`) |
| **Fokus Fitur** | **FITUR 3 — Dashboard Sensor & Atmosfer (`P0-02`)** |
| **Tujuan Utama** | Memastikan keempat sensor perangkat (**GPS**, **Accelerometer `TYPE_ACCELEROMETER`**, **Siang/Malam & Ambient Light `TYPE_LIGHT`**, **Magnetic Field `TYPE_MAGNETIC_FIELD`**) serta integrasi data cuaca real-time **Open-Meteo API** berfungsi akurat, hemat baterai sesuai **5 Prinsip Emas Sensor Kuliah**, dan tampil transparan beserta status/akurasinya di **Dashboard Sensor & Atmosfer**. |
| **Teknologi / Bahasa** | Android Native — **Java 11** (`SensorManager`, `SensorEventListener`, `FusedLocationProviderClient` / `LocationManager`, `HttpURLConnection` + `ExecutorService`, `AppCompatDelegate`) |
| **Target Milestone** | • **`M1` (30 Nov 2026):** Fondasi 4 sensor & klien Open-Meteo<br>• **`M2` (1 Des 2026):** Dashboard Sensor & Atmosfer + validasi 4 sensor & cuaca<br>• **`M3` (2–3 Des 2026):** Integrasi tengah jalan dengan **Rayhan (Fitur 1)** & **Faqih (Fitur 2)** di 1 HP fisik<br>• **`M4` (3–6 Des 2026):** Kalibrasi akurasi 4 sensor, uji *fallback* offline/indoor, & QA HP fisik<br>• **`M5` (7–9 Des 2026):** Freeze APK `v1.0-demo`, Slide 4/6/7 PPT, gladi `scrcpy`, & Live Demo (**9 Des 2026**) |

---

## 2. Checklist Tugas Harian per Milestone

### Tahap 1 — Fondasi Sensor, Manifest & Hook Repository (`M1`: 30 Nov 2026)
- [x] Pastikan izin (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`) dan deklarasi `<uses-feature ... android:required="false" />` (`gps`, `accelerometer`, `light`, `compass`) sudah terpasang di `app/src/main/AndroidManifest.xml`.
- [x] Siapkan fondasi UI & controller sensor di `SensorDashboardFragment.java` dan `fragment_sensor_dashboard.xml` (kartu cuaca + grid 2×2 sensor: GPS, Accelerometer, Ambient Light, Magnetic Field).
- [x] Terapkan **5 Prinsip Emas Sensor** dasar pada `SensorDashboardFragment.java`: pengecekan `sensor != null`, `SENSOR_DELAY_UI`, registrasi di `onResume()` & `unregisterListener()` di `onPause()`, serta *zero allocation* (`System.arraycopy` ke array anggota kelas).
- [x] Siapkan *hook* state konteks di `SantapRepository.java` (`updateLocation`, `updateWeatherContext`, `updateAmbientLux`) untuk menyuplai data ke Fitur 1 (AI Engine) dan Fitur 2 (Peta).
- [x] **Buat layanan Open-Meteo Weather API (`WeatherApiService.java`)**: memanggil `api.open-meteo.com` (`temperature_2m`, `relative_humidity_2m`, `rain`, `weather_code`, `is_day`), memetakan kode WMO ke label cuaca Indonesia, dan menyinkronkan ke `SantapRepository`.

### Tahap 2 — Dashboard Sensor, Cuaca Real-Time & Akurasi (`M2`: 1 Des 2026)
- [x] Implementasikan pembacaan **Accelerometer (`TYPE_ACCELEROMETER`)** dengan rumus $\Delta g = |\sqrt{x^2+y^2+z^2} - 9.81|$ pada `SensorDashboardFragment.java`.
- [x] Implementasikan pembacaan **Ambient Light (`TYPE_LIGHT`)** + *Auto Dark Mode Hysteresis* (`< 10 Lux` Dark Mode, `> 80 Lux` Light Mode, `10–80 Lux` *deadband*) serta sinkronisasi `repository.updateAmbientLux(lux)`.
- [x] Implementasikan pembacaan **Magnetic Field (`TYPE_MAGNETIC_FIELD` + `TYPE_ACCELEROMETER`)** dengan `getRotationMatrix()` + `getOrientation()` untuk menghasilkan sudut Azimuth (`0°–360°`) & label arah mata angin.
- [x] **Hubungkan Open-Meteo API ke `SantapRepository` & UI (`SensorDashboardFragment`, `MoodAnalysisFragment`, `MapCompassFragment`)**: `SantapRepository.refreshWeatherAsync(...)` mengambil cuaca secara *async* via `ExecutorService` dan memperbarui `tvSensorWeatherTitle`, `tvSensorWeatherDetail`, serta header Fitur 1 saat `onResume()` / lokasi berubah.
- [x] **Implementasikan pelaporan Tingkat Akurasi & Status Keempat Sensor (`onAccuracyChanged`)**: `SensorDashboardFragment.java` kini memperbarui tingkat akurasi nyata (`Tinggi / Sedang / Rendah / Tidak Stabil`) via `onAccuracyChanged` & `event.accuracy`, serta memperbarui `tvGpsStatus` secara live (izin lokasi, status provider GPS, & akurasi `±m`).
- [x] **Tambahkan *Auto-Init* GPS & Cuaca Latar Belakang saat Dashboard Utama aktif (`onResume`/`onPause`)**: `MainActivity.java` kini otomatis meminta izin lokasi, membaca `getLastKnownLocation()` + `LocationListener` (`GPS_PROVIDER` & `NETWORK_PROVIDER`), menyinkronkan Open-Meteo saat lokasi aktif/berpindah (`> 500 m`), dan wajib memanggil `removeUpdates()` pada `onPause()`.

### Tahap 3 — Integrasi Tengah Jalan dengan Tim (`M3`: 2–3 Des 2026)
- [x] Pastikan saat koordinat GPS berubah (dari GPS perangkat maupun *Mode Kampus* di Fitur 2), `SantapRepository.updateWeatherContext(...)` otomatis diperbarui dari Open-Meteo dan jarak POI + header Fitur 1 ter-refresh (serta akurasi GPS tetap terjaga dari `MapCompassFragment`).
- [x] Pastikan konteks **Siang/Malam** dan *Auto Dark Mode* (`TYPE_LIGHT` + `SharedPreferences` + jam lokal/Open-Meteo `is_day`) terpusat di `SantapRepository.applyAmbientLightReading(...)` & `restoreThemePreference(...)`, dipantau di `MainActivity` dan `SensorDashboardFragment` sehingga langsung aktif di malam hari dan konsisten lintas tab.
- [x] Verifikasi konsumsi sensor di layar lain milik tim (`MoodAnalysisFragment` untuk *Shake*, `PlaceDetailActivity` untuk Kompas Arah, `MapCompassFragment` untuk GPS) agar semuanya patuh **5 Prinsip Emas** tanpa bentrok atau menyedot baterai di latar belakang.

### Tahap 4 — QA, Uji Offline, Ketahanan & Kalibrasi Fisik (`M4`: 3–6 Des 2026)
- [x] **Mitigasi Offline Open-Meteo (`R-01`)**: simpan *cache* cuaca terakhir di `SharedPreferences` (`santap_weather_cache`) saat berhasil *fetch*, dengan indikator sumber di UI (*Open-Meteo API* / *Cache Offline Open-Meteo* / *Default Offline*). *(Opsional tambahan: tombol Weather Preset Demo Hujan/Terik bila ingin simulasi manual saat presentasi).*
- [x] **Mitigasi GPS Indoor / Provider Mati (`R-02`)**: `MainActivity` & `SensorDashboardFragment` menangani `onProviderDisabled`, izin ditolak, dan `getLastKnownLocation()` dengan fallback aman Surabaya (`-7.2820, 112.7944`) + status informatif di `tvGpsStatus` (terverifikasi lewat unit test `SensorStatusFormatterTest`).
- [x] **Uji *Auto Dark Mode* (`TYPE_LIGHT`)**: teruji langsung di **Samsung SM-A336E** (`TCS3701 Light`); `0.0 Lux` memicu `Gelap (Dark Mode)`, tersimpan di `santap_theme_prefs.xml` (`night_mode=2`), stabil di *deadband* `10–80 Lux`, dan state tab **Sensor** tetap terjaga saat rotasi / *recreate*.
- [x] **Audit *Lifecycle Hygiene* & Rotasi Layar**: terverifikasi via `dumpsys sensorservice`, `dumpsys location`, `android layout`, dan `logcat` di **Samsung SM-A336E** (`LSM6DSOTR Accelerometer`, `TCS3701 Light`, `AK09918C Magnetometer`): semua sensor & GPS (`ProviderRequest[OFF]`) langsung berhenti saat `onPause()` / tombol *Home*, rotasi Portrait $\leftrightarrow$ Landscape mulus tanpa crash (`AndroidRuntime:E` kosong).
- [ ] *(Opsional / Bonus jika sempat)* Tambahkan monitoring **Step Counter (`TYPE_STEP_COUNTER`)** dengan pengecekan `sensor != null` & fallback aman bila izin `ACTIVITY_RECOGNITION` belum diberikan *(Samsung SM-A336E terkonfirmasi memiliki `Step Counter` hardware).*

### Tahap 5 — Persiapan Demo & Pertahanan Q&A (`M5`: 7–9 Des 2026)
- [ ] Uji menyeluruh di **1 HP Android fisik** yang akan dipakai demo (pastikan HP memiliki keempat sensor lengkap: GPS, Accelerometer, Light, Magnetometer).
- [ ] Siapkan konten **Slide 4 (*Sensor Android & Peta yang Digunakan*)**, **Slide 6 (*Alur Demo*)**, dan **Slide 7 (*Evaluasi Uji Coba*)** pada deck 7 Slide PPT kelompok.
- [ ] Gladi resik **Live Demo Langkah 3** via USB / `scrcpy` (8 Des) dan hafalkan jawaban Q&A dosen (9 Des).

---

## 3. Struktur File Java & Layout yang Dikerjakan

```text
app/src/main/
├── AndroidManifest.xml                                  # Izin lokasi/internet + <uses-feature android:required="false">
├── java/com/santap/app/
│   ├── data/
│   │   ├── SantapRepository.java                        # Hook updateLocation, updateWeatherContext, updateAmbientLux
│   │   └── remote/
│   │       └── WeatherApiService.java                   # Klien HTTP Open-Meteo API + parser WMO + WeatherSnapshot
│   └── ui/
│       ├── main/
│       │   └── MainActivity.java                        # Auto-init konteks GPS + Open-Meteo di onResume/onPause
│       ├── sensor/
│       │   └── SensorDashboardFragment.java             # Dashboard 4 sensor + cuaca + status & akurasi real-time
│       ├── mood/
│       │   └── MoodAnalysisFragment.java                # Konsumen Shake (TYPE_ACCELEROMETER) & ringkasan cuaca
│       ├── map/
│       │   └── MapCompassFragment.java                  # Konsumen GPS/FusedLocation & pemicu refresh cuaca lokasi baru
│       └── detail/
│           └── PlaceDetailActivity.java                 # Konsumen Kompas Digital (Accelerometer + Magnetometer)
└── res/layout/
    └── fragment_sensor_dashboard.xml                    # Layout kartu cuaca Open-Meteo & grid 2x2 monitoring 4 sensor
```

---

## 4. Spesifikasi Teknis Inti (Quick Reference)

### A. Spesifikasi 4 Sensor Inti + 1 Opsional (`SANTAP_SSOT.md` Bagian 5 & 10.2)

| No | Sensor / API | Rumus & Ambang Batas | Delay & Siklus Hidup | Output di UI & Repository |
|:-:|:---|:---|:---|:---|
| 1 | **GPS / Location** (`FusedLocationProviderClient` / `LocationManager`) | Default Surabaya: `-7.2575, 112.7521`; Haversine jarak ke POI | *Auto Init* di `onResume()`, `removeUpdates` di `onPause()` | Lat/Lon, akurasi (`±m`), status provider + pemicu Open-Meteo |
| 2 | **Accelerometer** (`Sensor.TYPE_ACCELEROMETER`) | $\text{Mag} = \sqrt{a_x^2 + a_y^2 + a_z^2}$, $\Delta g = |\text{Mag} - 9.81\text{ m/s}^2|$ (`> 12.0` = *Shake!*, debounce `1000 ms`) | `SENSOR_DELAY_UI` (`onResume`/`onPause`) | Nilai $\Delta g$, status Diam/*Shake!*, & akurasi sensor |
| 3 | **Ambient Light & Siang/Malam** (`Sensor.TYPE_LIGHT` + `is_day`) | `< 10 Lux` $\to$ Dark Mode; `> 80 Lux` $\to$ Light Mode; `10–80 Lux` $\to$ *Deadband*; `< 50 Lux` / `is_day=0` = Malam; `> 1000 Lux` & `is_day=1` = Siang Terik | `SENSOR_DELAY_UI` (`onResume`/`onPause`) | Nilai `Lux`, mode terang/gelap, status Siang/Malam, `updateAmbientLux()` |
| 4 | **Magnetic Field / Kompas** (`TYPE_MAGNETIC_FIELD` + `TYPE_ACCELEROMETER`) | `getRotationMatrix()` + `getOrientation()` $\to$ $\text{Azimuth} = (\text{toDegrees}(\text{orientation}[0]) + 360) \bmod 360$ | `SENSOR_DELAY_UI` (`onResume`/`onPause`) | Sudut `0°–360°`, arah mata angin (Utara/Timur/Selatan/Barat), akurasi magnetometer |
| 5 | **Step Counter** *(Opsional/Bonus)* (`TYPE_STEP_COUNTER`) | Akumulasi langkah sesi; jika lelah berjalan prioritaskan jarak $\le 400\text{ m}$ | `SENSOR_DELAY_UI` + cek `sensor != null` | Status opsional di monitor sensor |

### B. Checklist Kepatuhan **5 Prinsip Emas Sensor Kuliah** (`F-09`)
1. **Always Check Availability:** Wajib cek `sensor != null` sebelum `registerListener()`. Jika sensor tidak ada di perangkat/emulator, tampilkan `"● Tidak Tersedia"` tanpa *crash*.
2. **Match Delay to Use Case:** Seluruh sensor wajib memakai `SensorManager.SENSOR_DELAY_UI` (dilarang `SENSOR_DELAY_FASTEST`).
3. **Strict Lifecycle Hygiene:** `registerListener()` hanya di `onResume()`, dan `unregisterListener()` **wajib** di `onPause()`.
4. **Zero Allocation in Callback:** Di dalam `onSensorChanged(SensorEvent event)`, dilarang membuat array/objek baru berulang; gunakan ulang array anggota kelas (`System.arraycopy`).
5. **Graceful Hardware Fallback & Optional Manifest:** Seluruh `<uses-feature>` sensor di `AndroidManifest.xml` diset `android:required="false"`.

### C. Kontrak Open-Meteo Weather API (Gratis, Tanpa API Key)
Endpoint yang dipanggil secara *async* (`ExecutorService`):
```text
https://api.open-meteo.com/v1/forecast?latitude={lat}&longitude={lon}&current=temperature_2m,relative_humidity_2m,rain,weather_code,is_day&timezone=auto
```
Field JSON `current` yang diparsing:
- `temperature_2m` (`float`) $\to$ suhu dalam `°C`
- `relative_humidity_2m` (`int`) $\to$ kelembapan udara `%` (ditampilkan di `tvSensorWeatherDetail`)
- `rain` (`float`) & `weather_code` (`int` kode WMO) $\to$ tentukan `isRaining` (`rain > 0` atau WMO `>= 51`) dan label cuaca Indonesia (*Cerah*, *Berawan*, *Gerimis*, *Hujan Ringan*, *Hujan Lebat*, *Badai Petir*)
- `is_day` (`int`: `1` = Siang, `0` = Malam) $\to$ disinkronkan ke `SantapRepository.updateWeatherContext(...)`

*Mitigasi Offline (`R-01`):* Simpan JSON/nilai cuaca terakhir ke `SharedPreferences`; jika timeout/offline, gunakan cache terakhir + tampilkan indikator sumber *(Offline Cache / Preset)* agar demo tetap berjalan mulus.

### D. Pemetaan Tingkat Akurasi Sensor (`onAccuracyChanged`)
| Konstanta `SensorManager` | Label Status di UI | Catatan |
|---|---|---|
| `SENSOR_STATUS_ACCURACY_HIGH` | `Akurasi: Tinggi` | Kondisi ideal (terutama Magnetometer) |
| `SENSOR_STATUS_ACCURACY_MEDIUM` | `Akurasi: Sedang` | Tetap terbaca normal |
| `SENSOR_STATUS_ACCURACY_LOW` | `Akurasi: Rendah` | Anjurkan kalibrasi angka 8 untuk kompas |
| `SENSOR_STATUS_UNRELIABLE` / `NO_CONTACT` | `Akurasi: Tidak Stabil` | Tampilkan peringatan tanpa menghentikan aplikasi |

---

## 5. Kontrak Integrasi dengan Tim

| Partner | Yang Kamu Berikan (Output) | Yang Kamu Terima / Jaga (Input & Batasan) |
|---|---|---|
| **Rayhan (Fitur 1 — AI Engine)** | • Update real-time ke `SantapRepository`: `updateWeatherContext(tempC, weatherCode, isRaining, isDay, summary)` & `updateAmbientLux(lux)` agar perhitungan `25% Cuaca` + `15% Siang/Malam` dan kalimat `ai_reason` selalu akurat.<br>• Nilai sensor & cuaca terpadu tanpa mengunci *main thread*. | • Jangan mengubah kontrak `SantapAiEngine` / `ContextFusionScorer` / callback *Shake* milik Fitur 1 (`MoodAnalysisFragment` menangani logika *Shake-to-SANTAP* sendiri dengan `1000 ms` debounce). |
| **Faqih (UI/UX + Fitur 2, 4, 5)** | • Nilai lokasi, cuaca Open-Meteo, & `isDay` di `SantapRepository` untuk mendukung konteks peta/detail.<br>• Data status & akurasi 4 sensor tampil rapi di `fragment_sensor_dashboard.xml` sesuai desain Material Design 3. | • Mempertahankan ID view di `fragment_sensor_dashboard.xml` (`tvSensorWeatherTitle`, `tvSensorWeatherDetail`, `tvGpsValue`, `tvGpsStatus`, `tvAccelValue`, `tvAccelStatus`, `tvLightValue`, `tvLightStatus`, `tvMagnetValue`, `tvMagnetStatus`) & menjaga gaya UI konsisten dengan tema warm culinary SANTAP. |

---

## 6. Skenario Uji Mandiri (*Test Cases*)

| No | Skenario Pengujian di HP Fisik | Kondisi / Aksi | Ekspektasi Hasil |
|:-:|:---|:---|:---|
| 1 | **Open-Meteo Real-Time Fetch** | Buka **Dashboard Sensor & Atmosfer** dengan internet aktif | Suhu (`°C`), kondisi cuaca/hujan, kelembapan (`%`), dan `Siang/Malam` terisi data nyata dari Open-Meteo (bukan angka statis `82%`), lalu otomatis tersinkron ke header cuaca di Fitur 1. |
| 2 | **Tutup & Buka Sensor Cahaya (`TYPE_LIGHT`)** | Tutup sensor cahaya di atas layar (`< 10 Lux`), lalu arahkan ke lampu (`> 80 Lux`), lalu tahan di kondisi redup (`10–80 Lux`) | Nilai `Lux` berubah real-time; `< 10 Lux` beralih ke Dark Mode, `> 80 Lux` kembali ke Light Mode, dan di `10–80 Lux` tema stabil (*deadband*, tidak berkedip). |
| 3 | **Goyangkan & Putar HP (`Accelerometer` & `Magnetometer`)** | Goyangkan HP tegas & putar HP `360°` di Dashboard Sensor | $\Delta g$ melonjak (`> 12.0 m/s²` menampilkan `"Shake!"`), Azimuth berubah `0°–360°` mengikuti arah mata angin, serta status & tingkat akurasi masing-masing sensor ter-update. |
| 4 | **Uji Offline & Dalam Gedung (`R-01` & `R-02`)** | Aktifkan **Airplane Mode** atau matikan izin GPS | Aplikasi **tidak crash**; cuaca memakai cache terakhir / preset fallback dengan label jelas, dan GPS jatuh aman ke lokasi terakhir / default Surabaya (`-7.2575, 112.7521`). |
| 5 | **Audit 5 Prinsip Emas & Lifecycle** | Tekan tombol *Home* (`onPause`), rotasi layar, atau buka di emulator tanpa sensor cahaya/kompas | Di `onPause()`, semua listener sensor berhenti; di perangkat tanpa sensor tertentu (`sensor == null`), kartu menampilkan `"● Tidak Tersedia"` tanpa force close. |

---

## 7. Cheat Sheet Live Demo (Langkah 3) & Q&A Dosen

### Alur Demo Kamu saat Presentasi (9 Des 2026)
1. Buka tab **Dashboard Sensor & Atmosfer** (**Langkah 3** setelah demo AI & Shake oleh Rayhan).
2. Tunjukkan ke dosen & asisten pemantauan *real-time* **Suhu, Kondisi Hujan, Kelembapan, dan Siang/Malam** dari **Open-Meteo API** beserta nilai **4 Sensor Perangkat** (GPS, Accelerometer, Ambient Light, Magnetometer).
3. **Tutup sensor cahaya** di bagian atas layar HP untuk membuktikan pembacaan `TYPE_LIGHT` turun `< 10 Lux` dan memicu **Auto Dark Mode** secara langsung, lalu buka kembali.
4. Putar/goyangkan HP sedikit untuk menunjukkan angka $\Delta g$, Azimuth kompas, serta **Status & Tingkat Akurasi Keempat Sensor** bergerak *real-time* (bukan data palsu/statis).

### Poin Jawaban Jika Ditanya Dosen / Asisten
- **"Kenapa pakai Open-Meteo dan OpenStreetMap, bukan OpenWeather / Google Maps?"**
  $\to$ Open-Meteo dan `osmdroid` gratis tanpa kartu kredit/billing API key sehingga aman dari limit kuota saat demo, dan sesuai catatan perkuliahan (`GPSAPP`).
- **"Menjalankan 4 sensor sekaligus bukannya bikin baterai boros atau crash saat rotasi layar?"**
  $\to$ Kami menerapkan **5 Prinsip Emas Sensor**: `SENSOR_DELAY_UI` (bukan `FASTEST`), registrasi hanya di `onResume()` & wajib `unregisterListener()` di `onPause()`, *zero allocation* di `onSensorChanged()` dengan `System.arraycopy()`, pengecekan `sensor != null`, dan `android:required="false"` di Manifest.
- **"Apa fungsi `TYPE_LIGHT` selain untuk Dark Mode?"**
  $\to$ Mengacu studi *Journal of Marketing Research* (**Biswas et al., 2017**), tingkat pencahayaan memengaruhi preferensi makan. Di SANTAP, nilai Lux `TYPE_LIGHT` dipadukan dengan `is_day` Open-Meteo untuk menentukan konteks **Siang Terik (`> 1000 Lux`)** vs **Malam/Redup (`< 50 Lux`)** dalam bobot `15%` skor AI, selain *Auto Dark Mode Hysteresis* (`< 10` / `> 80 Lux`).
- **"Bagaimana membuktikan nilai sensor benar-benar dibaca perangkat dan bukan *hardcode*?"**
  $\to$ Kami membuktikannya langsung di Dashboard Sensor: menutup sensor cahaya mengubah angka Lux & tema Dark Mode secara seketika, menggoyangkan/memutar HP mengubah $\Delta g$ dan sudut Azimuth, serta menampilkan tingkat akurasi real-time dari `onAccuracyChanged()`.
