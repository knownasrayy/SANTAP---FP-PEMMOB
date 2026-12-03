# SANTAP Android QC Go / No-Go Sign-Off Report

## 1. Release Candidate Identity
- **Milestone:** `APK Freeze (7 Des 2026)` | `Pre-Demo Dry Run` | `Final Demo Day (9 Des 2026)`
- **Version:** `1.0-demo` (`versionCode 1`, `com.santap.app`)
- **Git Branch & Commit SHA:** `<branch> @ <short SHA>`
- **Working Tree Clean?** `YES` | `NO (list files)`
- **APK Artifact Path & Size:** `app/build/outputs/apk/debug/app-debug.apk (<X.XX MB>)`
- **QC Run Date & Executor:** `<YYYY-MM-DD HH:MM> — <Name>`

## 2. Automated Gate Evidence (`run-santap-qa.ps1 -BuildApk`)
| Check | Status (`PASS`/`FAIL`/`SKIP`) | Observed Evidence / Timing |
|---|---|---|
| Secrets Hygiene (`local.properties` untracked) | | |
| Manifest Optional Sensors (`android:required="false"`) | | |
| Sensor Lifecycle Audit (`registerListener`/`unregisterListener`) | | |
| Bundled AI/Seed Assets (`seed` + `santap_trained_model.json`) | | |
| `OfflineCoreVerificationTest` (36 POIs, Scorer, `< 300 ms`) | | |
| `HybridAiEngineVerificationTest` (JSON, Fallback, Shake `1000 ms`) | | |
| `KaggleModelParityVerificationTest` (10/10 Parity, Quota Saving) | | |
| `gradlew.bat assembleDebug` (JDK 17) | | |

## 3. Physical Device 5-Minute Smoke Matrix
- **Primary Demo Device:** `<Brand/Model, Android X (API XX), Sensors present>`
- **Backup Demo Device:** `<Brand/Model, Android X (API XX), Sensors present>`

| Smoke Step | Primary Device (`PASS`/`FAIL`/`UNRUN`) | Backup Device (`PASS`/`FAIL`/`UNRUN`) | Notes / Evidence |
|---|---|---|---|
| 1. Fresh Install, Cold Start & Auth | | | |
| 2. Airplane Mode AI (`ML Kaggle`/`Offline` `< 300 ms`) + Shake & Reset | | | |
| 3. Online Hybrid AI (`Gemini AI`) + Open-Meteo Weather | | | |
| 4. 4 Sensors Dashboard + Ambient Light Hysteresis (`<10 / >80 Lux`) | | | |
| 5. Map Pins (`Green/Yellow/Gray`), Detail Compass & `geo:` Intent | | | |
| 6. Favorites, History Badges & Vibe Tags Persistence (Cold Kill) | | | |

## 4. Defect Summary & Risk Acceptance
- **Open P0 Blockers:** `<count — must be 0 for GO>`
- **Open P1 Majors:** `<count + documented workaround if any>`
- **Open P2/P3 Known Issues:** `<count + brief list>`

## 5. Demo Day Contingency Readiness
- [ ] Both physical phones charged `>= 80%` with frozen APK installed & Surabaya map tiles cached.
- [ ] Offline Demo Mode verified end-to-end under Airplane Mode.
- [ ] `scrcpy` USB mirroring tested + backup recorded walkthrough video available.
- [ ] Frozen commit tagged (`v1.0-demo-freeze`) and APK backed up.

## 6. Final QC Verdict
- **Decision:** **`GO`** | **`CONDITIONAL GO`** | **`NO-GO`**
- **Rationale (Evidence-Based):** `<1-3 concise sentences summarizing why this build passes or what blocks it>`
- **Sign-Off:** Rayhan `[ ]` | Ni'mah `[ ]` | Faqih `[ ]`
