# QA & QC Project Context — SANTAP Android

> Single source of truth consumed by all workspace QA/QC skills under `.agents/skills/`.
> Grounded in observed repository files (`app/build.gradle`, `app/src/main/AndroidManifest.xml`, `SANTAP_SSOT.md`, and `app/src/`). Replace unknowns only when backed by direct evidence.

## Product
- **Name:** SANTAP (*Smart Adaptive Culinary & Mood Recommendation App*)
- **One-liner:** Native Android app that recommends culinary places around Surabaya by fusing user mood (emoji or Indonesian free-text), on-device ML + Gemini LLM, real-time weather, and 4 Android hardware sensors.
- **Type:** Native Android mobile application (`com.santap.app`, `versionName "1.0-demo"`, `versionCode 1` — observed in `app/build.gradle`)
- **Critical User Journeys (Top 7):**
  1. **Onboarding & Auth:** `SplashActivity` → `LoginActivity` / `RegisterActivity` → initial culinary preferences dialog (`dialog_initial_prefs.xml`) → `MainActivity`.
  2. **Mood & 3-Tier Hybrid AI Analysis (Fitur 1):** `MoodAnalysisFragment` emoji tap or Indonesian curhat prompt → `SantapAiEngine` (`LocalTrainedMoodModel` Kaggle ML → `LlmApiService` Gemini API → `OfflineMoodLexicon` fallback) → `ContextFusionScorer` ranked Surabaya POIs + reason badges.
  3. **Shake-to-Shuffle & Reset (Fitur 1 + Sensor):** Accelerometer shake (`> 2.7 G`, `1000 ms` debounce) triggers `weightedShuffleTopN` over Top-6 candidates and reveals Reset Urutan banner (`bg_shake_banner.xml`).
  4. **Interactive Map, Pin Coloring & Detail Compass (Fitur 2):** `MapCompassFragment` (OSMDroid + CartoDB Voyager, radius/price filters, custom map pin dialog, OSRM route) → `PlaceDetailActivity` (digital compass + `geo:` external navigation intent).
  5. **4-Sensor Live Dashboard & Auto-Theme (Fitur 3):** `SensorDashboardFragment` monitors GPS (FusedLocationProviderClient + Surabaya fallback), Accelerometer, Ambient Light (`< 10 Lux` dark / `> 80 Lux` light hysteresis + `updateAmbientLux`), and Magnetometer.
  6. **Favorites, AI History & Custom Vibe Tags (Fitur 4):** `FavoriteHistoryFragment` persists bookmarked POIs, displays AI source badges (`ML Kaggle` / `Gemini AI` / `Offline` / `Shake`), and edits `user_vibe_tags` that feed back into `ContextFusionScorer`.
  7. **Profile, Theme & Offline Resilience (Fitur 5):** `ProfileSettingsFragment` edits username/credentials/theme overrides and retains functionality cleanly under Airplane Mode / offline fallback.

## Tech Stack
- **Platform & Language:** Android Native, Java 11 (`sourceCompatibility`/`targetCompatibility JavaVersion.VERSION_11`, `compileSdk 34`, `minSdk 24`, `targetSdk 34` — `app/build.gradle`)
- **UI Toolkit:** XML Views + Material 3 (`com.google.android.material:material:1.12.0`, `androidx.appcompat:appcompat:1.7.0`, `constraintlayout:2.2.0`, `recyclerview:1.3.2`, `fragment:1.8.4`, `preference:1.2.1`)
- **Maps & Location:** OSMDroid `6.1.20` (`org.osmdroid:osmdroid-android:6.1.20`), Google Play Services Location `21.3.0`, Open-Meteo & OSRM HTTP services (`MapApiService.java`)
- **Persistence & Assets:** `SantapLocalPersistence.java` (`SharedPreferences` + JSON for favorites, `vibeTags`, custom map pins, and capped 50-entry AI history), `SessionManager.java` (SHA-256 hashed local credentials), `SantapRepository.java`, Room `2.6.1` declared in `app/build.gradle`, bundled assets `app/src/main/assets/seed_places_surabaya.json` (36 Surabaya POIs) and `app/src/main/assets/santap_trained_model.json` (`152.6 KB` Kaggle multi-task TF-IDF + Logistic Regression model)
- **AI / ML Stack:**
  - Tier 1: `LocalTrainedMoodModel.java` (pure Java 11 on-device inference from Kaggle notebook `rayhanagnankusuma/santap-ai-pemmob` v4)
  - Tier 2: `LlmApiService.java` (Gemini REST API, default model `gemini-flash-lite-latest`, configured via git-ignored `local.properties`)
  - Tier 3: `OfflineMoodLexicon.java` (deterministic Indonesian lexicon + synonym matcher)
  - Scoring: `ContextFusionScorer.java` (40% Mood / 25% Weather+Lux / 15% Distance / 20% Budget + `user_vibe_tags` bonus)

## Test Stack
- **Unit / Pure Java 11 Verification Suites (Observed & Executable):**
  - `app/src/test/java/com/santap/app/ai/OfflineCoreVerificationTest.java` — 36 POI seed integrity, 5 emojis, scorer formula, pin colors, `< 300 ms` latency.
  - `app/src/test/java/com/santap/app/ai/HybridAiEngineVerificationTest.java` — Gemini envelope JSON parsing, fallback routing, async `SantapAiEngine`, shake debounce `1000 ms`, live API probe + graceful fallback.
  - `app/src/test/java/com/santap/app/ai/KaggleModelParityVerificationTest.java` — 10/10 Kaggle Python vs Java 11 parity (`golden_parity_tests.json`), 3-tier API-quota saving verification.
- **Configured Android Test Libraries (`app/build.gradle`):**
  - `junit:junit:4.13.2` (`testImplementation` — declared; existing verification classes use standalone `main()` runners)
  - `androidx.test.ext:junit:1.2.1`, `androidx.test.espresso:espresso-core:3.6.1` (`androidTestImplementation` — declared; no `app/src/androidTest/` tests written yet)
- **Automated Local QA Runner:** `.agents/skills/android-qa-testing/scripts/run-santap-qa.ps1`
- **Build Command (Windows Host):**
  - `.\gradlew.bat assembleDebug --no-daemon "-Dorg.gradle.java.home=C:\Program Files\Microsoft\jdk-17.0.19.10-hotspot"`
  - Note: Default host `JAVA_HOME` is Java 25 (incompatible with Gradle 8.13); always pin JDK 17 explicitly.

## CI/CD
- **Platform:** None configured yet (no `.github/workflows/` detected in repo).
- **Release Gate Today:** Local verification via `run-santap-qa.ps1`, Gradle `assembleDebug`, and manual QC on physical Android devices prior to APK Freeze (7 Des 2026) and Demo Day (9 Des 2026).

## Environments
- **Local Dev / Build Machine:** Windows + PowerShell 5.1 + JDK 17 (`C:\Program Files\Microsoft\jdk-17.0.19.10-hotspot`) + Android SDK (`local.properties` → `sdk.dir`).
- **Physical Android Test Devices (Required for Sensor QC):** Primary demo device + backup phone (exact device models/API levels: *record per QC run in Go/No-Go report; emulator cannot validate real Lux, Magnetometer, or Shake feel*).
- **External Dependencies:** Gemini API (`LLM_API_KEY` in `local.properties`), Open-Meteo weather API, CartoDB/OSM map tiles, OSRM routing. All must degrade cleanly when offline or rate-limited.

## Quality Goals
- **Agreed Targets (`SANTAP_SSOT.md` & Verification Suites):**
  - Offline AI + Context Fusion latency: `< 300 ms` (target `F-09`)
  - Online Gemini API analysis timeout & budget: `<= 2.5 s` with guaranteed offline fallback (no crash, no hanging spinner)
  - Kaggle Python vs Java 11 inference parity: `100%` label match, max probability delta `< 1e-3` across golden test set (`kaggle/outputs/golden_parity_tests.json`)
  - API quota discipline: `0` remote LLM calls for emoji taps and high-confidence local ML prompts
  - Sensor hardware resilience (5 Prinsip Emas): `0` crashes on missing sensors, `100%` balanced `registerListener`/`unregisterListener` in `onResume`/`onPause`, `android:required="false"` for all 4 hardware features, zero allocations in `onSensorChanged`
  - Demo readiness: `0` P0/P1 blockers on primary & backup physical phones before APK Freeze (7 Des 2026)
- **Unknown / Not Yet Measured:** Line code coverage % (JaCoCo not configured); Espresso UI pass rate (no `androidTest` suite yet).

## Risk Areas
| Area | Risk Level | Impact × Likelihood | Evidence / Notes |
|---|---|---|---|
| 4 Hardware Sensors (`SensorDashboardFragment`, `MoodAnalysisFragment`, `PlaceDetailActivity`) | **Critical** | High × High | Device fragmentation (missing light/magnetometer sensors), battery drain if listener leaks on pause, compass gimbal/jitter, Ambient Light flicker without `<10 / >80 Lux` hysteresis. |
| 3-Tier Hybrid AI & Offline Fallback (`SantapAiEngine`, `LlmApiService`, `LocalTrainedMoodModel`) | **Critical** | High × Medium | Demo venue Wi-Fi failure, Gemini quota/429/timeout, malformed JSON responses, empty/slang/adversarial inputs, API key missing on teammate's build. |
| Map, GPS & Location Permissions (`MapCompassFragment`, `MapApiService`) | **Critical** | High × Medium | Runtime permission deny / "Don't ask again" flows, indoor GPS lock failure during demo (must fall back to Surabaya center `-7.2575, 112.7521`), OSMDroid tile cache when offline. |
| Android Lifecycle & Process Death (`MainActivity`, Fragments, `PlaceDetailActivity`) | **Important** | High × Medium | Screen rotation, dark/light auto-theme recreation loops (Lux sensor triggering `AppCompatDelegate`), backgrounding mid-AI-request causing detached-fragment crash (`isAdded()`). |
| Secrets & Build Hygiene (`local.properties`, `app/build.gradle`) | **Important** | High × Low | Accidental commit of `LLM_API_KEY`; Gradle failing on JDK 25 if JDK 17 not pinned; enforce HTTPS-only (no `usesCleartextTraffic="true"`). |
| Favorites, Vibe Tags & Local Persistence (`SantapRepository`, `SessionManager`) | **Monitor** | Medium × Medium | Data persistence across cold kill/relaunch; custom `user_vibe_tags` actually influencing `ContextFusionScorer` ranking. |

## Team
- **Headcount & Roles (Observed from `SANTAP_SSOT.md` v1.4):** 3 developers, 0 dedicated QA (Solo/Embedded Dev-QA ownership model):
  - **Rayhan** — PIC Fitur 1 (AI Engine, Kaggle ML, 36 POI Seed, QA/QC lead for AI & integration)
  - **Ni'mah** — PIC Fitur 3 (4 Hardware Sensors, Dashboard, 5 Prinsip Emas)
  - **Faqih** — Lead UI/UX + PIC Fitur 2, 4, 5 (Auth, Map/Compass, Favorites/History, Profile)
- **Milestones:** APK Freeze **7 Desember 2026**, Live Demo Day **9 Desember 2026**.

## Conventions
- **Branching:** Feature branches merged into `main`; verify clean `git status` and never stage `local.properties` or `.vscode/`.
- **Test Location & Naming:** Pure Java 11 verification tests live in `app/src/test/java/com/santap/app/ai/*VerificationTest.java`; future instrumented UI tests go in `app/src/androidTest/java/com/santap/app/`.
- **UI Identifiers:** Standard Android XML `android:id` values in `app/src/main/res/layout/*.xml` (prefer stable view IDs and `contentDescription` for Espresso/UI Automator and accessibility).
- **Evidence Standard:** Every QA/QC sign-off must record exact `git rev-parse --short HEAD`, APK path/build type, target device model + Android API level, and explicit `PASS` / `FAIL` / `BLOCKED` / `UNRUN` counts.
