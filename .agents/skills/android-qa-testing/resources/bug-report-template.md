# Android Bug Report & Deterministic Repro Template

> Use for every defect discovered during scripted QA, exploratory SBTM sessions, or Demo Day dry runs. Do not file vague symptoms without reproduction evidence.

## Summary
- **Bug ID:** `BUG-SANTAP-XXX`
- **Title:** `[Area/Fitur] Concise symptom under specific condition`
- **Severity:** `P0 (Blocker/Crash)` | `P1 (Major/Broken Core Flow)` | `P2 (Minor/Workaround Exists)` | `P3 (Cosmetic)`
- **Classification:** `Deterministic` | `Flaky (X/10 runs)` | `Device/Env-Specific` | `Data-Dependent`
- **Owner / PIC:** `Rayhan (Fitur 1 AI)` | `Ni'mah (Fitur 3 Sensor)` | `Faqih (UI + Fitur 2/4/5)`
- **Originating Test / Charter:** `[e.g., QA-F3-02 or SBTM Charter #2]`

## Environment & Build Evidence
- **Commit SHA:** `<output of git rev-parse --short HEAD>`
- **Build Artifact:** `app-debug.apk` (`versionName "1.0-demo"`)
- **Device & OS:** `<Model, e.g., Xiaomi Redmi Note 12 / Android 14 (API 34) — Physical or Emulator>`
- **Network State:** `Wi-Fi` | `Cellular` | `Airplane Mode` | `Throttled`
- **Hardware Sensors Present:** `GPS [Y/N]`, `Accel [Y/N]`, `Light [Y/N]`, `Magnetometer [Y/N]`
- **Locale / Theme:** `id-ID` / `Light` or `Dark`

## Minimal Reproduction Steps
*(Minimized one variable at a time; confirm failure after final cut)*
1. Precondition / initial app state: `...`
2. Step 1: `...`
3. Step 2: `...`
4. Observe failure.

## Expected vs. Actual Behavior
- **Expected:** `...` (cite `SANTAP_SSOT.md` rule or test ID if applicable)
- **Actual:** `...`

## Evidence Artifacts
- **Logcat Excerpt / Stack Trace:**
```text
<paste filtered adb logcat -d -s AndroidRuntime:E ... output>
```
- **Screenshot / Screen Recording Path:** `<path or link>`
- **Introducing Commit (`git bisect` if regression):** `<SHA or "Not a regression / initial implementation">`

## Determinism & Regression Guard (Fill Before Closing)
- **Determinism Notes:** `<pinned seed / exact prompt / sensor value / network stub>`
- **Regression Test Added:** `<path to test class/method>`
- **Red-then-Green Verified:**
  - [ ] Failed with exact symptom before fix (`RED`)
  - [ ] Passed after fix (`GREEN`, repeated 3+ runs)
  - [ ] Confirmed reverting fix turns test `RED` again
