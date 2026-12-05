# Task README — PIC Fitur 1: Analisis Mood & Rekomendasi AI (SANTAP)

> **Panduan Eksekusi Tugas Pribadi** — Disusun berdasarkan [SANTAP_SSOT.md](SANTAP_SSOT.md) (`SANTAP-SSOT-v1.4`)

---

## 1. Identitas & Ringkasan Peran

| Atribut | Detail |
|---|---|
| **Nama / NRP** | **Rayhan Agnan Kusuma** (`502724101`) |
| **Fokus Fitur** | **FITUR 1 — Analisis Mood & Rekomendasi AI (`P0-01`)** |
| **Tujuan Utama** | Memastikan AI Engine (Gemini / Groq + Offline Fallback), analisis mood (emoji & teks bebas), alasan kecocokan, skor rekomendasi, dan *Shake* acak ulang / reset filter berfungsi akurat dan cepat. |
| **Teknologi / Bahasa** | Android Native — **Java 11** (`LiveData` + `ExecutorService` + `Retrofit` + `Room`) |
| **Target Milestone** | • **`M1` (30 Nov 2026):** Fondasi data & scorer offline selesai<br>• **`M2` (1 Des 2026):** Core AI Engine + Shake logic siap diuji mandiri<br>• **`M3` (2 Des 2026):** Merge & integrasi dengan Ni'mah dan Faqih di 1 HP fisik<br>• **`M4` (3–6 Des 2026):** Uji ketahanan offline/online & QA fisik<br>• **`M5` (7–9 Des 2026):** Freeze APK, slide PPT, gladi, & Live Demo (**9 Des 2026**) |

---

## 2. Checklist Tugas Harian per Milestone

### Tahap 1 — Fondasi Data & Offline Core (`M1`: 30 Nov 2026)
- [x] Pastikan struktur proyek Java 11 & Gradle siap dipakai tanpa error (`app/build.gradle` sudah menginjeksi `BuildConfig.LLM_API_KEY` & `BuildConfig.LLM_MODEL` dari `local.properties`, dan `gradlew assembleDebug` lulus **BUILD SUCCESSFUL** menghasilkan `app-debug.apk`).
- [x] Verifikasi & lengkapi *seed* 30–50 POI kuliner di Room DB (`app/src/main/assets/seed_places_surabaya.json` — **36 POI kuliner Surabaya** lengkap dengan kolom wajib `price_tier`, `is_indoor`, `has_ac`, `food_temp`, `mood_tags`, `weather_tags`, `light_pref`, `base_rating`).
- [x] Buat model kontrak input-output AI (`app/src/main/java/com/santap/app/data/model/Place.java` + `ai/model/`):
  - [x] `MoodAnalysisInput.java`
  - [x] `ParsedMoodIntent.java`
  - [x] `ScoredPlace.java`
- [x] Implementasikan `OfflineMoodLexicon.java` (pemetaan 5 emoji mood cepat + kamus kata kunci gaul/informal Indonesia acuan IndoNLU `EmoT` & Kaggle `Food choices` dengan pencocokan batas kata).
- [x] Implementasikan `ContextFusionScorer.java` dengan rumus deterministik (`40% Mood + 25% Cuaca + 15% Siang/Malam + 20% Jarak` Haversine), klasifikasi warna pin (`Hijau >= 75`, `Kuning 50–74`, `Abu-abu < 50`), filter radius/harga, serta *weighted shuffle* Top-N untuk *Shake*.
- [x] Implementasikan `ReasonBuilder.java` untuk menghasilkan kalimat alasan kecocokan yang menyebut **Mood + Cuaca + Siang/Malam** beserta jarak.

### Tahap 2 — Hybrid LLM API, Logika Shake & Room Logging (`M2`: 1 Des 2026)
- [x] Simpan API Key Gemini di `local.properties` (terlindung oleh `.gitignore`, siap diekspos via `BuildConfig.LLM_API_KEY` saat merge base Android Studio).
- [x] Buat `LlmApiService.java` & `LlmRequestResponse.java` untuk mengirim prompt teks bebas ke **Gemini API (`gemini-flash-lite-latest`, backup `gemini-2.0-flash-lite`)** dengan *timeout* ketat (`<= 2.5 detik`, teruji live `1.84–2.28 detik`).
- [x] Buat `HybridMoodAnalyzer.java` yang menjalankan orkestrasi:
  - [x] Emoji cepat $\to$ langsung `OfflineMoodLexicon` (`< 300 ms`).
  - [x] Teks bebas + internet aktif $\to$ panggil `LlmApiService` (output JSON murni, teruji `source=llm_api`).
  - [x] Jika API error, timeout, atau JSON gagal di-parse $\to$ otomatis *fallback* ke `OfflineMoodLexicon` tanpa *crash*.
- [x] Implementasikan logika **Shake-to-SANTAP** di `SantapAiEngine.java` (menerima trigger `onShakeDetected()` dengan *debounce* `1000 ms`):
  - [x] *Weighted shuffle* dari daftar Top-6 tempat skor tertinggi agar hasil acak tetap relevan dengan mood & cuaca.
  - [x] Opsi `resetFilterAndRestoreOrder()` kembali ke daftar urutan skor default.
- [x] Siapkan model & kontrak pencatatan async Room DB via `ExecutorService` (`AiSessionLogger.java`, `MoodSessionLog.java`, `RecommendationLog.java`):
  - [x] Insert ke tabel `mood_sessions` (termasuk `analysis_source`: `llm_api` / `offline_fallback`).
  - [x] Insert ke tabel `recommendation_logs` (termasuk `total_score`, `distance_meters`, `ai_reason`, `triggered_by_shake`).

### Tahap 3 — Merge & Integrasi Tengah Jalan (`M3`: 2–3 Des 2026)
- [x] Pull & merge update base project Android Studio (UI/UX, OSMDroid Map, Routing) dari `origin/main` ke branch `AI-RAYHAN`.
- [x] Sambungkan konteks sensor & atmosfer (`updateWeatherContext`, `updateAmbientLux` dari `SensorDashboardFragment`, & callback `Shake` Accelerometer) ke `SantapRepository` / `SantapAiEngine` *(siap langsung menerima update Open-Meteo real-time dari modul Ni'mah)*.
- [x] Sambungkan `SantapAiEngine` (`analyzeMoodAsync`, `triggerShakeRecommendationAsync`, `resetAiOrderAndFilters`) + 36 POI seed Surabaya (`assets/seed_places_surabaya.json`) + `SessionManager` preferensi awal ke `MoodAnalysisFragment` & pin warna peta `MapCompassFragment` (**Faqih**).
- [x] Sambungkan pencatatan `mood_sessions`, `recommendation_logs`, & `AiHistoryItem` agar riwayat AI (beserta label `Gemini AI` / `Offline` / `Shake`) otomatis muncul di halaman Riwayat **Fitur 4** (`FavoriteHistoryFragment`), serta sinkronkan *vibe tags* Fitur 4 ke `ContextFusionScorer`.
- [x] **Bonus Nilai Tambah — Model ML Terlatih Sendiri di Kaggle (`santap-kaggle-tfidf-lr-v1.0`):**
  - [x] Notebook Kaggle tereksekusi penuh (v4): `https://www.kaggle.com/code/rayhanagnankusuma/santap-ai-pemmob` menggunakan **IndoNLU EmoT (`Twitter_Emotion_Dataset.csv` + `kamus_singkatan.csv`)**, **Kaggle `borapajo/food-choices`**, dan korpus kuliner mahasiswa Indonesia (**894 teks unik**, **1.200 fitur TF-IDF**).
  - [x] Metrik evaluasi asli: Emotion **5-Fold CV Macro-F1 `85,15%`** (Test Macro-F1 `84,32%`), FoodTemp/Atmosphere/Budget **Macro-F1 `100%`**.
  - [x] Diekspor ke `app/src/main/assets/santap_trained_model.json` (**152,6 KB**) + dijalankan pure Java 11 oleh `LocalTrainedMoodModel.java` (**`1,44 ms`**, paritas `0.000005` terhadap scikit-learn) dalam arsitektur **3-Tier Confidence-Based Hybrid AI** (hemat kuota Gemini API; Gemini hanya dipanggil bila *confidence* `< 0,65`).
  - [x] Grafik PPT tersimpan di `kaggle/outputs/confusion_matrix_emotion.png` & `kaggle/outputs/borapajo_comfort_food_eda.png`.
- [x] Push update integrasi & perbaikan QA/QC ke branch `main` di GitHub (`03383b5`, sudah ter-merge bersih dengan `origin/SENSOR-NIMAH`; APK siap di `app/build/outputs/apk/debug/app-debug.apk`).
- [ ] Lakukan *smoke test* alur Fitur 1–5 secara *end-to-end* di 2 HP Android fisik (HP demo utama + cadangan).

### Tahap 4 — QA, Uji Offline & Stress Test (`M4`: 3–6 Des 2026)
- [x] Uji skenario **Airplane Mode** (internet mati total): terverifikasi di JVM (`< 300 ms`, `OfflineCoreVerificationTest` `197 ms`) & emulator Android 17 tanpa crash.
- [x] Uji kasus tepi (*edge cases*): **17/17 probe adversarial & edge-case lulus** (input teks kosong, simbol, typo/slang Surabaya, prompt injection, koordinat default Surabaya, dan boost `user_vibe_tags` dari Fitur 4).
- [x] Audit QA/QC mendalam & perbaikan 12 defect (`P0`–`P3`), termasuk persistensi lokal lintas *cold-kill* (`SantapLocalPersistence`), live Open-Meteo, HTTPS-only, & **11/11** gerbang otomatis `.agents/skills/android-qa-testing/scripts/run-santap-qa.ps1 -BuildApk` **PASS**.
- [ ] Uji **10 variasi input** (5 emoji mood + 5 kalimat curhat mahasiswa) & **Shake fisik** berulang langsung di 2 HP Android fisik (verifikasi sensitivitas `> 12 m/s²`, *debounce* `1000 ms`, Ambient Light nyata, & Kompas 360°).

### Tahap 5 — Persiapan Demo & Pertahanan Q&A (`M5`: 7–9 Des 2026)
- [ ] Pastikan build APK `v1.0-demo` (7 Des) bebas error dengan API key valid di perangkat demo.
- [ ] Review materi Slide 5 (*Arsitektur AI, Dataset & Rumus Skor*) untuk PPT kelompok.
- [ ] Gladi resik **Live Demo Langkah 2** via `scrcpy` (8 Des) dan siapkan jawaban Q&A dosen (9 Des).

---

## 3. Struktur Package & Kelas Java yang Dikerjakan

Usulan struktur folder agar terisolasi rapi dan minim konflik saat merge dengan tim:

```text
app/src/main/java/com/santap/app/
├── ai/
│   ├── model/
│   │   ├── MoodAnalysisInput.java      # Payload konteks (teks, emoji, lokasi, cuaca, lux, isDay, initialFoodPref)
│   │   ├── ParsedMoodIntent.java       # Hasil ekstraksi emosi, food_temp, atmosphere, max_price, analysis_source
│   │   └── ScoredPlace.java            # Output final: Place + totalScore + distanceMeters + pinColor + aiReason
│   ├── HybridMoodAnalyzer.java         # Orkestrator Online LLM API <-> Offline Fallback
│   ├── OfflineMoodLexicon.java         # Pemetaan 5 emoji & kamus kata kunci Indonesia (IndoNLU + Kaggle)
│   ├── ContextFusionScorer.java        # Perhitungan S_total (40/25/15/20) + warna pin + weighted shuffle shake
│   └── ReasonBuilder.java              # Pembentuk kalimat alasan kecocokan (Mood + Cuaca + Siang/Malam)
└── data/
    └── remote/
        ├── LlmApiService.java          # Interface Retrofit untuk Gemini / Groq API
        └── LlmRequestResponse.java     # DTO request/response JSON LLM
```

---

## 4. Spesifikasi Teknis Inti (Quick Reference)

### A. Pemetaan 5 Emoji Mood Cepat
| Emoji / Pilihan | `detectedEmotion` | Target `food_temp` | Target Suasana / Tag | Target `maxPriceTier` |
|---|---|---|---|---|
| **Stres** | `stres` | `hot_soup` / `warm` | `dim_cozy`, *comfort food* manis/hangat | `2` / `3` (bebas) |
| **Lelah** | `lelah` | `hot_soup` / `warm` | `is_indoor`, jarak dekat | `2` |
| **Senang** | `senang` | `neutral` / `any` | *nongkrong*, `santai`, rating tinggi | `3` |
| **Hemat** | `hemat` | `neutral` / `any` | `price_tier = 1` (hemat/warung) | `1` |
| **Lapar** | `lapar` | `warm` / `neutral` | Porsi mengenyangkan (`warung`/`resto`) | `2` |

### B. Kontrak JSON System Prompt LLM (Gemini / Groq)
Instruksikan LLM untuk **hanya mengembalikan JSON valid** tanpa markdown pembungkus agar parsing `Gson` aman:
```json
{
  "emotion": "stres | lelah | senang | hemat | lapar | santai",
  "food_temp": "hot_soup | warm | cold_fresh | neutral",
  "atmosphere": "indoor_cozy | indoor_ac | any",
  "max_price": 1,
  "reason_hint": "ringkasan singkat keinginan pengguna dalam bahasa Indonesia"
}
```
*Aturan keamanan (`SANTAP_SSOT.md` Bagian 11.1):* API Key wajib disimpan di `local.properties` $\to$ diakses via `BuildConfig.LLM_API_KEY`. Dilarang melakukan *hardcode* API key ke file Java atau GitHub.

### C. Rumus Skor Kecocokan Total ($S_{\text{total}} \in [0, 100]$)
Untuk setiap tempat makan di Room DB (`places`), hitung:
$$S_{\text{total}} = 0.40 \cdot S_{\text{mood}} + 0.25 \cdot S_{\text{cuaca}} + 0.15 \cdot S_{\text{siang/malam}} + 0.20 \cdot S_{\text{jarak}}$$

1. **$S_{\text{mood}}$ (40%):** Kecocokan `detectedEmotion`, `initialFoodPref` user, & `max_price` terhadap `mood_tags`, `user_vibe_tags` (dari Fitur 4), `food_temp`, dan `price_tier`.
2. **$S_{\text{cuaca}}$ (25%):**
   - Jika `is_raining == true` atau suhu $< 25^\circ\text{C}$ $\to$ beri skor tinggi untuk `is_indoor == true` & `food_temp` (`hot_soup`/`warm`).
   - Jika suhu $> 31^\circ\text{C}$ dan tidak hujan $\to$ beri skor tinggi untuk `has_ac == true` & `food_temp == cold_fresh`.
3. **$S_{\text{siang/malam}}$ (15%):**
   - Gabungan nilai Lux (`TYPE_LIGHT`) & status `is_day` (Open-Meteo / jam lokal):
   - **Malam / Redup** (`< 50 Lux` atau `is_day == 0`) $\to$ utamakan `weather_tags` berisi `night` & `light_pref = dim_cozy`.
   - **Siang Terik** (`> 1000 Lux` dan `is_day == 1`) $\to$ utamakan `is_indoor = true`, `has_ac = true`, & `light_pref = bright_ac`.
4. **$S_{\text{jarak}}$ (20%):**
   $$S_{\text{jarak}} = \max\left(0,\; 100 \cdot \left(1 - \frac{d_{\text{meter}}}{R_{\text{maks}}}\right)\right)$$
   dengan $d_{\text{meter}}$ dihitung via rumus Haversine (`Location.distanceBetween`) dan default $R_{\text{maks}} = 3000\text{ m}$.

**Pemetaan Warna Pin untuk Peta (Fitur 2):**
- **Hijau (`GREEN`):** $S_{\text{total}} \ge 75$
- **Kuning (`YELLOW`):** $50 \le S_{\text{total}} < 75$
- **Abu-abu (`GRAY`):** $S_{\text{total}} < 50$

### D. Aturan Aksi *Shake* di Fitur 1
- Terima callback *Shake* dari sensor `TYPE_ACCELEROMETER` ($\Delta g > 12.0\text{ m/s}^2$, *debounce* `1000 ms`).
- Lakukan **Acak Ulang Cerdas (*Weighted Shuffle*)** pada kandidat **Top 5–8 skor tertinggi** (agar hasil acak tetap nyambung dengan mood & cuaca, bukan tempat asal-asalan) dan tampilkan pilihan teratas atau perbarui daftar + reset filter aktif.
- Catat `triggered_by_shake = true` pada `recommendation_logs`.

### E. Tabel Room DB yang Terkait Langsung
- **Baca:** `places`, `users` (kolom `initial_food_pref`).
- **Tulis (Async via `ExecutorService`):**
  - `mood_sessions` (`user_id`, `timestamp_ms`, `raw_mood_input`, `detected_emotion`, `user_lat`, `user_lon`, `weather_temp_c`, `weather_code`, `is_raining`, `ambient_lux`, `day_night_context`, `light_context`, `analysis_source`).
  - `recommendation_logs` (`session_id`, `place_id`, `total_score`, `distance_meters`, `ai_reason`, `triggered_by_shake`).

---

## 5. Kontrak Integrasi dengan Tim

| Partner | Yang Kamu Terima (Input) | Yang Kamu Berikan (Output) |
|---|---|---|
| **Ni'mah (Fitur 3 — Sensor & Cuaca)** | • Data konteks real-time via `ViewModel`/`LiveData`: `lat`, `lon`, `weatherTempC`, `weatherCode`, `isRaining`, `ambientLux`, `isDay` (`siang`/`malam`).<br>• Event callback `onShakeDetected()` dari Accelerometer. | • Tidak mengubah logika sensor; hanya mengonsumsi nilai konteks & event *shake*. |
| **Faqih (UI/UX + Fitur 2, 4, 5)** | • Daftar `List<Place>` dari Room DB + `initialFoodPref` user aktif.<br>• Trigger aksi UI: klik emoji, input teks prompt + tombol Analisis, tombol Reset Filter. | • `LiveData<List<ScoredPlace>>` terurut (skor `0–100`, warna pin `GREEN/YELLOW/GRAY`, jarak meter, & `aiReason`) untuk daftar **Fitur 1** & pin peta **Fitur 2**.<br>• Data riwayat tersimpan di `mood_sessions` & `recommendation_logs` untuk **Fitur 4**. |

---

## 6. Skenario Uji Mandiri (*Test Cases*)

| No | Skenario Input & Konteks | Mode | Ekspektasi Hasil |
|:-:|:---|:---|:---|
| 1 | Klik Emoji **Hemat** + Siang Terik (`33°C`, `>1000 Lux`) | Offline Lexicon | Muncul tempat `price_tier = 1` dengan skor tertinggi, selesai `< 300 ms`, alasan menyebut hemat + panas/siang. |
| 2 | Prompt: *"lagi capek banget butuh yang berkuah hangat dan murah"* + Hujan (`24°C`, Malam) | Online LLM API | LLM mengembalikan JSON (`emotion=lelah`, `food_temp=hot_soup`, `max_price=1`), daftar atas berisi warung/bakmi kuah indoor terdekat. |
| 3 | Prompt teks bebas saat **Airplane Mode ON** | Offline Fallback | Tidak *crash*, langsung berpindah ke `OfflineMoodLexicon` (`analysis_source = offline_fallback`), tetap muncul alasan kecocokan. |
| 4 | Goyangkan HP (**Shake**) di halaman Fitur 1 | Sensor Trigger | Rekomendasi teratas teracak dari kelompok Top-N (atau filter ter-reset), log tercatat dengan `triggered_by_shake = true`, tidak terpanggil ganda dalam `1000 ms`. |
| 5 | Cek Logcat & Riwayat **Fitur 4** | Database Async | Tidak ada exception Room *main thread*; `mood_sessions` & `recommendation_logs` tersimpan dan tampil di Riwayat. |

---

## 7. Cheat Sheet Live Demo (Langkah 2) & Q&A Dosen

### Alur Demo Kamu saat Presentasi (9 Des 2026)
1. Pilih salah satu **Emoji Mood** cepat (misal *Lelah* / *Hemat*) atau ketikkan prompt bebas: *"lagi capek banget butuh yang berkuah hangat dan murah"*.
2. Tunjukkan ke dosen bahwa daftar rekomendasi langsung muncul beserta **skor kecocokan** dan **alasan yang memadukan Mood + Cuaca + Siang/Malam**.
3. **Kocok HP (*Shake*)** satu kali secara tegas untuk mendemonstrasikan fitur **Acak Ulang Rekomendasi AI / Reset Filter**.

### Poin Jawaban Jika Ditanya Dosen / Asisten
- **"Bagaimana jika internet kelas mati sehingga AI gagal?"**
  $\to$ Aplikasi memakai arsitektur **Hybrid AI + Local SSOT**: jika LLM API (Gemini/Groq) timeout/offline, sistem otomatis beralih ke **Offline Indonesian Mood Lexicon** (berbasis dataset IndoNLU `EmoT` & Kaggle `Food choices`) + rumus skor deterministik di Room DB yang berjalan `< 300 ms`.
- **"Dari mana angka skor kecocokan tempat makan dihitung?"**
  $\to$ Menggunakan formula transparan **Context-Aware Scorer**: `40% Mood + 25% Cuaca (Open-Meteo) + 15% Siang/Malam & Cahaya (TYPE_LIGHT) + 20% Jarak (Haversine)`.
- **"Kenapa pakai JSON terstruktur, bukan chat bebas dari LLM?"**
  $\to$ Agar hasil AI konsisten, bisa diaudit dengan rumus deterministik terhadap katalog lokal di Room DB, latensi lebih cepat, dan tidak menimbulkan halusinasi nama restoran yang sebenarnya tidak ada di sekitar pengguna.
