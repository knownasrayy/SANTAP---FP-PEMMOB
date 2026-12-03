---
name: android-qc-release-gate
description: >-
  Run evidence-based Android Quality Control (QC) and Go/No-Go release readiness gates
  for SANTAP APK Freeze (7 Des 2026) and Live Demo Day (9 Des 2026). Binds every sign-off
  decision to exact commit SHA, built APK artifact, automated QA output, physical-device
  smoke verification, defect severity budget, and Demo Day offline fallback readiness.
  Use when asked to do QC, check release readiness, run a Go/No-Go gate, prepare APK
  freeze, verify demo readiness, or sign off a build ("QC aplikasi", "cek siap demo",
  "release readiness", "go no-go", "APK freeze", "smoke test sebelum demo", "audit final").
  Not for: detailed bug hunting or test-case execution (use android-qa-testing) or
  AI/ML model tuning and eval rubrics (use android-ai-qa).
---

# Android QC Release & Demo Gate — SANTAP

Synthesizes `qa-skills/release-readiness` (strict evidence-based Go/No-Go) and `awesome-mobile-agent-skills/mobile-qa-process` (release checklists, physical-device sign-off, rollback plans) for SANTAP `v1.0-demo`.

**Read first:** [`.agents/qa-project-context.md`](../../qa-project-context.md) and [resources/go-no-go-checklist-template.md](resources/go-no-go-checklist-template.md).

## Non-Negotiable QC Rules

1. **Evidence Over Confidence:** Never sign off with "seems fine" or "should work." Every check must cite a concrete artifact: commit SHA (`git rev-parse --short HEAD`), `run-santap-qa.ps1` output, APK file path + size, and the exact physical device + Android API level tested.
2. **Honest Accounting:** Report every gate item as `PASS`, `FAIL`, `BLOCKED`, or `UNRUN`. An `UNRUN` P0 check (for instance, physical sensor verification when no phone is connected) means the verdict is **CONDITIONAL / NO-GO** until executed on real hardware — never silently mark it `PASS`.
3. **Defect Severity Gate:**
   - **P0 (Crash / Data Loss / Broken Demo Core Flow):** `0` allowed → automatic **NO-GO**.
   - **P1 (Major Feature Defect with Painful Workaround):** `0` open without explicit documented workaround & team sign-off.
   - **P2 / P3 (Minor / Cosmetic):** Documented as known issues; do not block demo if core flow is solid.

## Step 1: Freeze Candidate & Verify Automated Evidence

Run the full automated QC gate including debug APK build:

```powershell
# Confirm clean working tree (no untracked secrets, no dirty uncommitted code)
git status --short
git rev-parse --short HEAD

# Run automated static audits + 3 Java 11 AI/Parity suites + JDK 17 Gradle assembleDebug
powershell -ExecutionPolicy Bypass -File ".agents/skills/android-qa-testing/scripts/run-santap-qa.ps1" -BuildApk
```

Verify:
- `local.properties` is NOT tracked or staged (`Secrets Hygiene = PASS`).
- All 3 Java 11 suites (`OfflineCore`, `HybridAiEngine`, `KaggleModelParity`) = `PASS`.
- `app/build/outputs/apk/debug/app-debug.apk` builds cleanly with exit code `0`.

## Step 2: 5-Minute Physical-Device Smoke Protocol (Before APK Freeze & Demo Day)

Install the exact frozen APK on **two physical Android phones** (Primary Demo Phone + Backup Phone) and execute this ordered 5-minute smoke run:

1. **Cold Launch & Auth (30s):** Fresh install → Splash → Login/Register → `MainActivity` renders cleanly.
2. **Offline-First Proof (60s):** Toggle **Airplane Mode ON** → tap emoji + submit Indonesian curhat text → results load `< 300 ms` with `ML Kaggle` / `Offline` badge → shake phone (`> 2.7 G`) → Top-6 shuffles & `Reset Urutan` restores order.
3. **Online Hybrid AI & Weather (60s):** Toggle **Airplane Mode OFF** → submit novel prompt → weather & recommendations load cleanly without timeout crash.
4. **4 Sensors & Hysteresis (60s):** Open `SensorDashboardFragment` → verify GPS (or Surabaya fallback), Accelerometer, Magnetometer, and cover/uncover Ambient Light sensor (`< 10 Lux` Dark / `> 80 Lux` Light without flicker).
5. **Map, Compass & Persistence (90s):** Open `MapCompassFragment` (verify Green/Yellow/Gray pins) → tap POI → verify `PlaceDetailActivity` compass rotation + `geo:` navigation intent → bookmark POI + add custom vibe tag → kill & relaunch app → verify Favorite & History persist.

## Step 3: Demo Day Contingency & Rollback Readiness (9 Desember 2026)

Confirm all 4 demo-resilience mitigations before issuing **GO**:
- [ ] **Backup Hardware:** Frozen `app-debug.apk` installed and pre-logged-in on **2 physical Android phones** (battery `>= 80%`).
- [ ] **Wi-Fi Failure Plan:** Verified 100% functional in **Airplane Mode** using bundled `santap_trained_model.json` + `seed_places_surabaya.json` + cached OSMDroid tiles around Surabaya/ITS.
- [ ] **Screen Mirroring:** `scrcpy` (USB cable tested) + backup recorded demo video ready in case projector/USB fails.
- [ ] **Rollback Tag:** Last known-good commit tagged (e.g., `v1.0-demo-freeze`) and its `.apk` archived safely before any last-minute polish commits.

## Step 4: Issue Versioned Go / No-Go Verdict

Fill out [resources/go-no-go-checklist-template.md](resources/go-no-go-checklist-template.md) completely and declare one unambiguous verdict:
- **GO:** All automated checks `PASS`, all P0 physical-device smoke tests `PASS` on primary + backup phones, `0` P0 bugs, Demo contingencies ready.
- **CONDITIONAL GO:** Automated checks `PASS` and core demo flows `PASS`, with explicitly documented minor P1/P2 workarounds agreed by Rayhan, Ni'mah, and Faqih.
- **NO-GO:** Any automated build/test failure, any open P0 bug, secrets hygiene violation, or unrun P0 physical-device smoke checks.

## Verification & Done When

- [ ] Release candidate commit SHA, branch, and APK file size/timestamp are recorded.
- [ ] `run-santap-qa.ps1 -BuildApk` exited `0` with verbatim summary attached.
- [ ] Physical-device 5-minute smoke checklist has explicit per-item status (`PASS` / `FAIL` / `BLOCKED` / `UNRUN`) with device model & API level.
- [ ] Open defects list is reconciled against severity gate (`0` P0 blockers).
- [ ] Final **GO / CONDITIONAL GO / NO-GO** report is completed using [resources/go-no-go-checklist-template.md](resources/go-no-go-checklist-template.md).
