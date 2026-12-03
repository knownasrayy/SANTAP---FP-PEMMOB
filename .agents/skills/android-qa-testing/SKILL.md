---
name: android-qa-testing
description: >-
  Plan and execute Android Quality Assurance (QA) for the SANTAP native Java 11 app:
  mobile testing pyramid, Android lifecycle and process-death checks, 5 Prinsip Emas
  sensor audits, offline-first and Airplane Mode resilience, runtime permissions,
  session-based exploratory bug hunting, and deterministic bug reproduction.
  Use when asked to QA or test the Android app, audit sensors or lifecycle, run test
  matrices, test offline mode, investigate or reproduce a bug, or run automated QA
  checks ("QA aplikasi", "test android", "audit sensor", "cek offline", "reproduce bug",
  "exploratory testing", "bug bash").
  Not for: evaluating AI/ML model accuracy or Gemini prompt safety (use android-ai-qa),
  or final Go/No-Go release/demo sign-off (use android-qc-release-gate).
---

# Android QA Testing — SANTAP

Synthesizes mobile QA strategy, Android lifecycle/offline engineering (`awesome-mobile-agent-skills`), and structured mobile testing, SBTM exploratory testing, and deterministic bug reproduction (`qa-skills`) for SANTAP (`com.santap.app`).

**Read first:** [`.agents/qa-project-context.md`](../../qa-project-context.md) for stack, risk areas, build commands, and quality targets.

## Quick Route

| Goal | Action | Reference / Tool |
|---|---|---|
| Run automated baseline QA checks (static + 3 Java 11 suites + optional debug APK build) | Run Step 1 (`run-santap-qa.ps1`) | [scripts/run-santap-qa.ps1](scripts/run-santap-qa.ps1) |
| Execute feature-by-feature QA test matrix (Auth + Fitur 1–5) | Run Step 2 & Step 3 | [references/santap-test-matrix.md](references/santap-test-matrix.md) |
| Audit 4 Android sensors, lifecycle, process death & offline resilience | Run Step 2 (Lifecycle & Sensor Audit) + Step 3 (ADB/Device) | [references/santap-test-matrix.md](references/santap-test-matrix.md) |
| Run a time-boxed exploratory bug bash (SBTM) | Run Step 4 (45–60 min charter + HICCUPS) | Section 4 below |
| Turn a vague bug into a minimal repro + regression test | Run Step 5 (Reproduce → Minimize → Red-then-Green) | [resources/bug-report-template.md](resources/bug-report-template.md) |

## Mobile Testing Pyramid (SANTAP Adaptation)

Target effort split so feedback stays fast and deterministic:
- **70% Unit & Pure Java Logic:** `ContextFusionScorer`, `OfflineMoodLexicon`, `LocalTrainedMoodModel`, `HybridMoodAnalyzer`, `ReasonBuilder`, seed JSON integrity (`app/src/test/java/com/santap/app/ai/`).
- **20% Integration & Static Hygiene:** Async `SantapAiEngine` + fallback/debounce, `AndroidManifest.xml` hardware flags, balanced `SensorManager` lifecycle hooks, `Room`/`SharedPreferences` persistence.
- **7% UI & Component State:** Activity/Fragment rotation, Dark/Light auto-theme switch, empty/error states, permission denial dialogs, RecyclerView updates.
- **3% End-to-End Physical Device Flows:** Full journey on real Android hardware (GPS outdoors/indoors, real Lux transitions, physical Shake, Compass heading, OSRM map + Airplane Mode toggle).

## Step 1: Run Automated Baseline QA Gate

Always run the local PowerShell QA runner first to capture objective commit-bound evidence before manual device testing:

```powershell
# Fast QA gate (static manifest/sensor checks + 3 pure Java 11 suites)
powershell -ExecutionPolicy Bypass -File ".agents/skills/android-qa-testing/scripts/run-santap-qa.ps1"

# Full QA gate including Gradle debug APK build (uses JDK 17)
powershell -ExecutionPolicy Bypass -File ".agents/skills/android-qa-testing/scripts/run-santap-qa.ps1" -BuildApk
```

Do not skip static checks or fabricate results. If a check cannot run (e.g., no physical device connected via `adb`), record it explicitly as **UNRUN / BLOCKED**, never **PASS**.

## Step 2: Android Lifecycle, Sensor & Offline Static Audit

When reviewing PRs or auditing Android code, verify these hard invariants:

1. **5 Prinsip Emas Sensor (`SensorDashboardFragment`, `MoodAnalysisFragment`, `PlaceDetailActivity`):**
   - `AndroidManifest.xml` declares `android:required="false"` for `gps`, `accelerometer`, `light`, and `compass`.
   - Every `getDefaultSensor(...)` return value is null-checked before `registerListener(...)` (missing hardware must show graceful fallback UI, never `NullPointerException`).
   - `registerListener` happens in `onResume()` and `unregisterListener(this)` happens in `onPause()` — never leave listeners running in background.
   - Sampling rate is `SENSOR_DELAY_UI` (never `SENSOR_DELAY_FASTEST`).
   - Zero object allocations inside `onSensorChanged` (pre-allocated `float[]` buffers, throttle UI updates, apply hysteresis `< 10 Lux` / `> 80 Lux` for Ambient Light).
2. **Lifecycle & Process-Death Survival:**
   - Background callbacks (AI analysis, Open-Meteo, OSRM) guard UI touches with `isAdded() && getContext() != null` (or Activity `!isFinishing() && !isDestroyed()`).
   - Configuration change (rotation or Lux-triggered Dark/Light mode change) does not lose active results, duplicate network calls, or trigger infinite theme-recreation loops.
   - Cold process kill (`adb shell am kill com.santap.app`) restores user session, favorites, and vibe tags cleanly from disk.
3. **Offline-First & Flaky Network Rules:**
   - Local assets (`seed_places_surabaya.json`, `santap_trained_model.json`) and local state (`SessionManager`, favorites, history) are authoritative for offline flows — UI never deadlocks waiting for network.
   - Timeouts and HTTP errors (`429`, `500`, DNS fail, Airplane Mode) fall back deterministically and surface non-blocking status badges (`Offline` / `ML Kaggle`).

## Step 3: Physical Device & ADB QA Execution

Run the full test cases in [references/santap-test-matrix.md](references/santap-test-matrix.md) on at least one physical Android device (emulator cannot validate Lux, Magnetometer, or real Shake physics). Useful `adb` verification commands:

```powershell
# Verify connected devices and Android API level
adb devices -l
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk

# Install fresh debug APK (clean install test)
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Toggle Airplane Mode for offline testing (requires device support / manual toggle if restricted)
adb shell cmd connectivity airplane-mode enable
adb shell cmd connectivity airplane-mode disable

# Test runtime location permission denial & revoke
adb shell pm revoke com.santap.app android.permission.ACCESS_FINE_LOCATION
adb shell pm revoke com.santap.app android.permission.ACCESS_COARSE_LOCATION

# Simulate process death while app is backgrounded
adb shell input keyevent KEYCODE_HOME
adb shell am kill com.santap.app

# Capture filtered crash / ANR logs for bug reports
adb logcat -d -s AndroidRuntime:E SantapAiEngine:W LlmApiService:W ActivityManager:E
```

## Step 4: Exploratory Testing (SBTM Bug Bash)

Before APK Freeze or after merging a teammate's branch, run focused **45–60 minute** Session-Based Test Management (SBTM) sessions using charters:

```text
Explore [target feature/flow]
  with [device condition, network state, or adversarial data]
  to discover [crashes, UX confusion, state leaks, or spec violations]
```

Apply **FEW HICCUPS** heuristics while exploring:
- **History / Claims:** Does behavior match `SANTAP_SSOT.md` (pin thresholds `>=75 / 50-74 / <50`, `<10 / >80 Lux`, `1000 ms` shake debounce)?
- **User Expectations / Familiarity:** Can a first-time user (or lecturer during demo) understand what every badge, compass needle, and shake banner means without explanation?
- **World / Real Conditions:** Indoor dim lighting + weak GPS + Airplane Mode + Indonesian slang/typos + rapid tab switching + back button spam.

Tag live session notes as `BUG`, `RISK`, `QUESTION`, `IDEA`, or `NOTE`. Every reproducible exploratory bug must graduate into an automated test or matrix regression item.

## Step 5: Deterministic Bug Reproduction & Regression

Never jump straight to patching a vague symptom ("sensor kadang error" or "rekomendasi salah"). Follow the strict loop:
1. **Extract dimensions:** Build/commit SHA, physical device + Android API, exact steps, input prompt/sensor values, expected vs actual, `logcat` excerpt.
2. **Reproduce → Minimize → Isolate → Capture:** Confirm the failure first, then remove one variable at a time until you have the minimal steps or minimal unit test.
3. **Classify honestly:** Separate **Flaky** (flips on same device/commit across repeated runs) from **Device/Env-Specific** (e.g., phone lacks Light sensor or runs Android 14 permission rules) and **Data-Dependent** (specific prompt/POI).
4. **Red-then-Green Regression:** For logic/AI/data bugs, write a deterministic Java 11 assertion that fails BEFORE the fix (red), apply the fix (green), and verify reverting the fix turns it red again.
5. **Log cleanly** using [resources/bug-report-template.md](resources/bug-report-template.md).

## Verification & Done When

- [ ] `run-santap-qa.ps1` ran against the current commit SHA and output was recorded verbatim.
- [ ] Static sensor/manifest/lifecycle checks passed (`0` unbalanced listeners, `required="false"` intact, no secrets in git).
- [ ] Target flows in [references/santap-test-matrix.md](references/santap-test-matrix.md) were executed with explicit `PASS` / `FAIL` / `BLOCKED` / `UNRUN` status (physical device vs emulator clearly noted).
- [ ] Every defect found is filed with [resources/bug-report-template.md](resources/bug-report-template.md), minimal repro steps, severity (`P0`–`P3`), and logcat/screenshot evidence.
- [ ] Any fixed logic bug has a deterministic regression check proven red-before-fix and green-after-fix.
