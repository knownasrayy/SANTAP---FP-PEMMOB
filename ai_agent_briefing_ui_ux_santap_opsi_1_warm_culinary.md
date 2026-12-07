# AI Agent Execution Briefing: UI/UX Implementation — SANTAP (Opsi 1: Warm Culinary)

> **Target Eksekutor:** AI Coding Agent (Android Studio Native — Java 11 + XML Material Design 3)  
> **Referensi Utama:** `SANTAP-SSOT-v1.4`  
> **Tema Terpilih:** **Opsi 1 — Warm Culinary** (*Classic 5-Tab Bottom Navigation*)  
> **Aturan Keras:** **TANPA Login Google**. Seluruh autentikasi menggunakan form lokal (Email & Password) berbasis `Room Database` / `SharedPreferences`.

---

## 1. Konteks & Batasan Teknis (Strict Constraints)

1. **Bahasa & SDK:** **Java 11 (Java Native)**, XML Views (bukan Jetpack Compose), `minSdk 24`, menggunakan pustaka **Material Components for Android (`com.google.android.material`)** versi Material Design 3 (`Theme.Material3.DayNight.NoActionBar`).
2. **Peta:** Menggunakan `org.osmdroid.views.MapView` (`osmdroid-android`), **bukan** Google Maps SDK.
3. **Kepatuhan Rubrik Penilaian UI & Sensor:**
   - Wajib menggunakan `MaterialCardView` dan `RecyclerView` untuk daftar data agar antarmuka rapi.
   - Wajib menyediakan **UI Fallback / Empty State** yang jelas jika salah satu sensor perangkat keras tidak tersedia (`sensor == null`) atau daftar favorit kosong.
   - Wajib mendukung **Light Mode & Dark Mode** penuh (`values/colors.xml` & `values-night/colors.xml`) untuk mendukung fitur *Auto Dark Mode* berbasis `Sensor.TYPE_LIGHT` (Hysteresis: `< 10 Lux` Dark, `> 80 Lux` Light).
4. **Konvensi Penamaan ID XML:** Gunakan format `camelCase` atau `snake_case` yang konsisten dan deskriptif (contoh: `etEmail`, `btnLogin`, `rvRecommendations`, `tvWeatherTemp`, `mapView`).

---

## 2. Design System & Token Warna (Warm Culinary)

Buat dua file resource warna: `res/values/colors.xml` (Light) dan `res/values-night/colors.xml` (Dark).

### 2.1 Palet Warna

| Token / Nama Resource | Light Mode (`values/colors.xml`) | Dark Mode (`values-night/colors.xml`) | Penggunaan |
| :--- | :--- | :--- | :--- |
| `santap_primary` | `#E65100` | `#FF7043` | Tombol utama, *active tab*, header cuaca, aksen utama |
| `santap_on_primary` | `#FFFFFF` | `#FFFFFF` | Teks/ikon di atas `santap_primary` |
| `santap_primary_soft` | `#FFF3E0` | `#3E2723` | Latar belakang *chip* aktif, *badge*, banner *Shake* |
| `santap_background` | `#FFF8F0` | `#1C1917` | Latar belakang utama seluruh layar |
| `santap_surface` | `#FFFFFF` | `#292524` | Latar belakang `MaterialCardView`, *Bottom Sheet*, *Input* |
| `santap_surface_variant` | `#F5ECE3` | `#36302E` | Kotak alasan AI, latar ikon sekunder, *tab container* |
| `santap_text_primary` | `#1F1A17` | `#FAFAF9` | Judul, teks utama |
| `santap_text_muted` | `#6E6259` | `#A8A29E` | Subjudul, jarak, deskripsi sekunder |
| `santap_border` | `#EADFD5` | `#44403C` | Garis tepi (*stroke* `1dp`) kartu dan input |
| `score_high` | `#2E7D32` | `#43A047` | Lencana & Pin Peta skor AI $\ge 75$ |
| `score_medium` | `#F59E0B` | `#FBBF24` | Lencana & Pin Peta skor AI $50 - 74$ |
| `score_low` | `#6B7280` | `#9CA3AF` | Lencana & Pin Peta skor AI $< 50$ |
| `santap_danger` | `#DC2626` | `#EF4444` | Tombol Logout, ikon hapus favorit |

### 2.2 Tipografi & Bentuk (*Shape & Spacing*)
- **Corner Radius:** Kartu utama `16dp`–`20dp`, Tombol & Input `12dp`, *Chip* & *Badge* `50dp` (pil).
- **Padding Layar Standar:** `16dp` horizontal & vertikal.
- **Jarak Antar Elemen:** `12dp` antar kartu di `RecyclerView`, `16dp` antar seksi.

---

## 3. Arsitektur Navigasi & Daftar File Layout XML

Buat struktur Activity & Fragment berikut:

| No | File Layout XML | Class Java Terkait | Peran |
| :-: | :--- | :--- | :--- |
| 1 | `activity_splash.xml` | `SplashActivity.java` | Cek sesi login (`SharedPreferences`) $\to$ arahkan ke `LoginActivity` atau `MainActivity`. |
| 2 | `activity_login.xml` | `LoginActivity.java` | Halaman Login lokal (**tanpa tombol Google**). |
| 3 | `activity_register.xml` | `RegisterActivity.java` | Halaman Daftar akun + `ChipGroup` Preferensi Makanan Awal. |
| 4 | `activity_main.xml` | `MainActivity.java` | Container `FragmentContainerView` + `BottomNavigationView` (5 Tab). |
| 5 | `fragment_mood_analysis.xml` | `MoodAnalysisFragment.java` | **Fitur 1:** Analisis Mood & Rekomendasi AI + *Shake*. |
| 6 | `fragment_map_compass.xml` | ada []`MapCompassFragment.java` | **Fitur 2:** Peta Kuliner OSMDroid + Filter Radius & Harga. |
| 7 | `activity_place_detail.xml` | `PlaceDetailActivity.java` | **Fitur 2 (Lanjutan):** Detail Restoran + Widget Kompas Digital + Navigasi. |
| 8 | `fragment_sensor_dashboard.xml` | `SensorDashboardFragment.java` | **Fitur 3:** Dashboard Monitoring 4 Sensor Real-Time & Atmosfer. |
| 9 | `fragment_favorite_history.xml` | `FavoriteHistoryFragment.java` | **Fitur 4:** `TabLayout` Favorit Saya (+ Tag Suasana) & Riwayat AI. |
| 10 | `fragment_profile_settings.xml` | `ProfileSettingsFragment.java` | **Fitur 5:** Profil, Pengaturan Akun, Izin Sensor/GPS & Logout. |

### File Item & Menu Pendukung:
- `res/menu/bottom_nav_menu.xml` (5 item: `nav_ai`, `nav_map`, `nav_sensor`, `nav_favorite`, `nav_profile`).
- `res/layout/item_place_recommendation.xml` (Kartu tempat makan untuk `RecyclerView` di Fitur 1).
- `res/layout/item_favorite_place.xml` (Kartu favorit dengan tombol hapus & "+ Beri Tag Suasana").
- `res/layout/item_ai_history.xml` (Kartu riwayat pencarian AI di Fitur 4).
- `res/layout/dialog_vibe_tags.xml` (Dialog pilihan *Tag Suasana* di Fitur 4).

---

## 4. Spesifikasi Detail Per Halaman (Blueprint Eksekusi)

### 4.1 `activity_splash.xml`
- Root: `ConstraintLayout` dengan background `santap_background`.
- Tengah: `MaterialCardView` (radius `24dp`, warna `santap_primary`) berisi ikon/logo **SANTAP**, di bawahnya `TextView` judul **"SANTAP"** (`28sp`, bold) dan *tagline* singkat *"Kuliner Sesuai Atmosfer & Perasaan"*.
- Bawah: `LinearProgressIndicator` (indeterminate) tipis.

### 4.2 `activity_login.xml` (**Tanpa Login Google**)
- Root: `ScrollView` $\to$ `LinearLayout` (vertical, padding `24dp`, gravity `center_horizontal`).
- Header: Ikon kuliner di dalam kotak membulat `santap_primary`, judul **"Masuk ke SANTAP"**, subjudul deskriptif.
- Form:
  - `TextInputLayout` (`Widget.Material3.TextInputLayout.OutlinedBox`) untuk **Email** (`etEmail`, `inputType="textEmailAddress"`).
  - `TextInputLayout` (Outlined, `endIconMode="password_toggle"`) untuk **Password** (`etPassword`, `inputType="textPassword"`).
- Aksi Utama: `MaterialButton` penuh (`match_parent`, tinggi `52dp`, radius `12dp`) teks **"Masuk"** (`btnLogin`).
- Footer: Teks horizontal *"Belum punya akun?"* + tombol teks **"Daftar di sini"** (`tvGoToRegister`) berwarna `santap_primary`.
- **PENTING:** Jangan tambahkan tombol "Login with Google" atau OAuth pihak ketiga lainnya.

### 4.3 `activity_register.xml`
- Root: `ScrollView` $\to$ `LinearLayout` (vertical, padding `24dp`).
- Header: Tombol kembali ke Login + judul **"Buat Akun SANTAP"**.
- Form: `TextInputLayout` untuk **Nama Lengkap** (`etName`), **Email** (`etEmail`), dan **Password** (`etPassword`).
- Preferensi Makanan Awal:
  - Label **"Pilih Preferensi Makanan Awal"**.
  - `ChipGroup` (`cgInitialPrefs`, `singleSelection="false"`) berisi 6 `Chip` (`Widget.Material3.Chip.Filter`): *Berkuah Hangat*, *Pedas*, *Hemat*, *Kafe/Nugas*, *Minuman Segar*, *Manis*.
- Aksi Utama: `MaterialButton` **"Daftar & Mulai"** (`btnRegister`).

### 4.4 `activity_main.xml`
- Root: `ConstraintLayout`.
- Atas: `FragmentContainerView` (`fragmentContainer`) mengisi ruang di atas navigasi bawah (`0dp` height, constrained top-to-top parent, bottom-to-top `bottomNavigation`).
- Bawah: `BottomNavigationView` (`bottomNavigation`) dengan `app:menu="@menu/bottom_nav_menu"`, `app:labelVisibilityMode="labeled"`:
  1. **AI** (`ic_auto_awesome`)
  2. **Map** (`ic_map`)
  3. **Sensor** (`ic_sensors`)
  4. **Favorit** (`ic_favorite`)
  5. **Profil** (`ic_person`)

### 4.5 `fragment_mood_analysis.xml` (Fitur 1 — AI & Shake)
- Root: `NestedScrollView` $\to$ `LinearLayout` (vertical, padding `16dp`).
- **1. Kartu Header Atmosfer (`MaterialCardView`, warna `santap_primary`):**
  - Kiri: Nama kota (`tvCity`, mis. *"Surabaya • Malam"*), suhu & kondisi cuaca (`tvWeatherSummary`, mis. *"26°C • Hujan Ringan"*).
  - Kanan: Ikon cuaca + label kecil *"Open-Meteo"*.
- **2. Pemilih Mood Cepat (5 Emoji):**
  - Label *"Bagaimana perasaanmu saat ini?"*.
  - `LinearLayout` horizontal (5 tombol/kartu seimbang dengan `layout_weight="1"`): **Stres (😫)**, **Lelah (😮‍💨)**, **Senang (😄)**, **Hemat (💸)**, **Lapar (🤤)**.
- **3. Input Prompt AI:**
  - `LinearLayout` horizontal: `TextInputLayout` (*"Lagi pengen makan apa hari ini?"*, `etAiPrompt`) + `MaterialButton` ikon kirim AI (`btnSendPrompt`).
- **4. Banner Shake Detection (`MaterialCardView`, warna `santap_primary_soft`, stroke putus-putus/tipis):**
  - Menampilkan ikon ponsel bergetar + teks *"Bingung? Kocok HP-mu untuk acak ulang rekomendasi AI!"* (juga bisa diklik sebagai tombol cadangan simulasi).
- **5. Daftar Rekomendasi (`RecyclerView`, `rvRecommendations`):**
  - Menggunakan `item_place_recommendation.xml`: Nama tempat, kategori + jarak + harga, **Badge Skor Warna** (`score_high`/`score_medium`/`score_low`), dan kotak `santap_surface_variant` berisi **Alasan Kecocokan AI (Mood + Cuaca + Siang/Malam)**.

### 4.6 `fragment_map_compass.xml` (Fitur 2 — Peta OSMDroid)
- Root: `ConstraintLayout`.
- **Bar Filter Atas (`LinearLayout` di atas peta, background `santap_surface`):**
  - `HorizontalScrollView` berisi `ChipGroup` **Radius** (*500m, 1km, 3km*) dan `ChipGroup` **Harga** (*Semua, Hemat, Menengah, Premium*).
- **Area Peta:** `org.osmdroid.views.MapView` (`mapView`) mengisi sisa layar.
- **Legenda Skor (Pojok Kiri Bawah):** Kartu kecil semi-transparan menampilkan titik warna Hijau ($\ge 75$), Kuning ($50-74$), Abu-abu ($< 50$).
- **FAB (Pojok Kanan Bawah):**
  - `FloatingActionButton` **Recenter GPS** (`fabRecenter`).
  - `ExtendedFloatingActionButton` atau tombol kecil **Mode Kampus** (`btnCampusPreset`) untuk cadangan demo di dalam ruangan.

### 4.7 `activity_place_detail.xml` (Fitur 2 — Detail & Kompas Digital)
- Root: `ScrollView` $\to$ `LinearLayout` (vertical, padding `16dp`).
- Header: Tombol kembali, kategori *chip*, Nama Tempat (`tvPlaceName`), alamat, jarak & rentang harga.
- **Kartu Alasan AI:** Kotak `santap_primary_soft` berisi skor (%) dan alasan kecocokan.
- **Widget Kompas Digital (`MaterialCardView`):**
  - Kiri: Judul *"Kompas Digital Arah Lokasi"*, nilai Azimuth & Bearing (`tvCompassAngle`), status akurasi sensor.
  - Kanan: `FrameLayout` lingkaran kompas (`80dp x 80dp`) dengan label mata angin (U, S, B, T) dan `ImageView` jarum kompas (`ivCompassNeedle`) yang dirotasi secara *real-time*.
  - *Fallback UI:* Jika `TYPE_MAGNETIC_FIELD` tidak ada, tampilkan teks *"Sensor Kompas tidak tersedia di perangkat ini"*.
- **Tag Suasana:** `ChipGroup` menampilkan *vibe tags* tempat makan.
- **Bar Tombol Bawah (2 Kolom):**
  - Tombol Outlined **"Simpan Favorit"** (`btnToggleFavorite`).
  - Tombol Primary **"Mulai Navigasi"** (`btnNavigate`, memicu *Implicit Intent* `geo:`).

### 4.8 `fragment_sensor_dashboard.xml` (Fitur 3 — 4 Sensor & Atmosfer)
- Root: `ScrollView` $\to$ `LinearLayout` (vertical, padding `16dp`).
- **Kartu Cuaca Utama (`MaterialCardView`, warna `santap_primary`):** Suhu, kondisi hujan, kelembapan, dan status **Siang/Malam**.
- **Grid 2x2 Monitoring 4 Sensor (`GridLayout` atau 2 baris `LinearLayout` horizontal):**
  1. **Kartu GPS / Location:** Lat/Lon, akurasi meter, lencana status.
  2. **Kartu Accelerometer:** Nilai $X, Y, Z$ & $\Delta g$, status *Shake*.
  3. **Kartu Ambient Light:** Nilai Lux, status *Auto Dark Mode* (`< 10 Lux` / `> 80 Lux`).
  4. **Kartu Magnetic Field:** Derajat Azimuth & arah mata angin.
- Setiap kartu wajib memiliki indikator status warna (Hijau: *Aktif / Akurasi Tinggi*, Merah/Abu: *Tidak Tersedia*).
- **Banner Info Lifecycle:** Kartu kecil di bawah yang menegaskan sensor didaftarkan di `onResume()` dan dihentikan di `onPause()`.

### 4.9 `fragment_favorite_history.xml` (Fitur 4 — Favorit & Riwayat)
- Root: `LinearLayout` (vertical).
- Atas: `TabLayout` (`tabLayout`) dengan 2 tab: **"Favorit Saya"** dan **"Riwayat AI"**.
- Bawah: `RecyclerView` (`rvFavHistory`) + `TextView` *Empty State* (`tvEmptyState`, `visibility="gone"`).
- Pada tab **Favorit Saya**, setiap item (`item_favorite_place.xml`) memiliki ikon hapus dan tombol **"+ Beri Tag Suasana"** yang membuka `AlertDialog` (`dialog_vibe_tags.xml`) berisi `ChipGroup` (*Cozy, Adem/AC, Cocok Hujan, Ramah Kantong, Nugas, Parkir Luas*).

### 4.10 `fragment_profile_settings.xml` (Fitur 5 — Profil & Pengaturan)
- Root: `ScrollView` $\to$ `LinearLayout` (vertical, padding `16dp`).
- **Kartu Profil (`MaterialCardView`):** Avatar melingkar (`ShapeableImageView` / inisial), Nama Lengkap (`tvProfileName`), Email (`tvProfileEmail`), lencana *"Akun Lokal"*.
- **Daftar Pengaturan (`MaterialCardView` berisi 4 baris menu yang dapat diklik):**
  1. *Edit Username & Foto Profil*
  2. *Ubah Password & Email*
  3. *Preferensi Makanan Awal*
  4. *Kelola Izin Sensor & GPS*
- **Tombol Keluar:** `MaterialButton` penuh berwarna `santap_danger` teks **"Keluar (Logout)"** (`btnLogout`) yang menghapus sesi `SharedPreferences` dan mengarahkan kembali ke `LoginActivity`.

---

## 5. Urutan Eksekusi yang Disarankan untuk AI Agent

Eksekusi secara bertahap agar setiap langkah dapat langsung di-*build* tanpa error di Android Studio:
1. **Tahap 1 (Fondasi Tema):** Buat `values/colors.xml`, `values-night/colors.xml`, `values/themes.xml`, dan `menu/bottom_nav_menu.xml`.
2. **Tahap 2 (Alur Auth & Shell):** Buat `activity_splash.xml`, `activity_login.xml`, `activity_register.xml`, dan `activity_main.xml` beserta navigasi dasar antar-Fragment di `MainActivity.java`.
3. **Tahap 3 (Fitur Inti P0):** Buat layout & *adapter* untuk `fragment_mood_analysis.xml`, `fragment_map_compass.xml`, `activity_place_detail.xml`, dan `fragment_sensor_dashboard.xml`.
4. **Tahap 4 (Fitur Pendukung P1):** Buat `fragment_favorite_history.xml`, `dialog_vibe_tags.xml`, dan `fragment_profile_settings.xml`.