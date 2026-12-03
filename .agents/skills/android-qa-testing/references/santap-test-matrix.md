# SANTAP Android QA Test Matrix

Execute against a recorded commit SHA, build (`app-debug.apk`), and physical Android device. Mark each case **`PASS`**, **`FAIL`**, **`BLOCKED`**, or **`UNRUN`** — never assume untested cases pass.

## 1. Auth, Onboarding & Cold Start (`SplashActivity`, `LoginActivity`, `RegisterActivity`)
| ID | Scenario | Steps / Input | Expected Result | Priority |
|---|---|---|---|---|
| QA-AUTH-01 | Cold start fresh install | Install APK on clean state, launch app | Splash renders smoothly (< 2s), routes to Login without crash | P0 |
| QA-AUTH-02 | Empty / invalid login validation | Submit blank email/password or malformed credentials | Inline validation feedback shown; no crash or unintended login | P1 |
| QA-AUTH-03 | Register + Initial Prefs dialog | Register new account → complete `dialog_initial_prefs.xml` | Account persisted in `SessionManager`; lands on `MainActivity` | P0 |
| QA-AUTH-04 | Session persistence across cold kill | Force-stop or `adb shell am kill com.santap.app`, relaunch | User stays logged in without re-entering credentials | P1 |

## 2. Fitur 1 — Mood Analysis & Shake Shuffle (`MoodAnalysisFragment`, `SantapAiEngine`)
| ID | Scenario | Steps / Input | Expected Result | Priority |
|---|---|---|---|---|
| QA-F1-01 | 5 Emoji fast path | Tap each of the 5 mood emojis one by one | Ranked Surabaya POIs update in `< 300 ms`; `0` remote Gemini calls; reason badge matches mood | P0 |
| QA-F1-02 | Indonesian curhat prompt (Online) | Enter `"capek abis praktikum, hujan, pengen kuah hangat murah"`, tap Send | Recommendations prioritize hot soup + budget `<= 1`; source badge shows `ML Kaggle` or `Gemini AI` | P0 |
| QA-F1-03 | Airplane Mode curhat prompt (Offline) | Enable Airplane Mode, submit novel curhat text | No crash, no infinite loader; returns results `< 300 ms` with `ML Kaggle` or `Offline` badge | P0 |
| QA-F1-04 | Physical Shake-to-Shuffle | Shake physical phone briskly (`> 2.7 G`) on Mood tab | Top-6 results shuffle via weighted randomization; Shake banner (`Reset Urutan`) appears | P0 |
| QA-F1-05 | Shake debounce (`1000 ms`) | Shake phone continuously 3–4 times within 1 second | Triggers at most 1 shuffle per 1000 ms; no UI flicker or duplicate log spam | P1 |
| QA-F1-06 | Reset Urutan | Tap Reset button on Shake banner | Restores deterministic Top-N score ordering; hides Shake banner | P1 |
| QA-F1-07 | Background during async request | Submit online prompt, immediately press Home or switch tab | No `IllegalStateException` / detached Fragment crash when async callback returns | P0 |

## 3. Fitur 2 — Map, Pin Coloring & Place Detail Compass (`MapCompassFragment`, `PlaceDetailActivity`)
| ID | Scenario | Steps / Input | Expected Result | Priority |
|---|---|---|---|---|
| QA-F2-01 | Map render & Pin colors | Open Map tab after Mood analysis | OSMDroid map centers on Surabaya/user; pins colored Green (`>= 75`), Yellow (`50–74`), Gray (`< 50`) | P0 |
| QA-F2-02 | Radius & price filters | Toggle radius/price filter chips | Visible pins and list update consistently; empty filter state handled gracefully | P1 |
| QA-F2-03 | Add custom map pin | Open `dialog_add_map_pin.xml`, add valid pin | Pin appears on map without crash; invalid/empty coordinates rejected cleanly | P2 |
| QA-F2-04 | Place Detail + Digital Compass | Tap a POI → open `PlaceDetailActivity`, rotate physical phone 360° | Compass needle rotates smoothly toward bearing; no crash if magnetometer absent (graceful message) | P0 |
| QA-F2-05 | External navigation intent (`geo:`) | Tap Navigate / Maps button in `PlaceDetailActivity` | Launches Google Maps or chooser via `geo:` intent; shows toast/fallback if no map app installed | P1 |
| QA-F2-06 | OSRM route offline resilience | Enable Airplane Mode, request route on map | Fails gracefully with clear non-blocking message; cached tiles/markers remain usable | P1 |

## 4. Fitur 3 — 4 Hardware Sensors & Auto-Theme (`SensorDashboardFragment`)
| ID | Scenario | Steps / Input | Expected Result | Priority |
|---|---|---|---|---|
| QA-F3-01 | Location permission grant & deny | Revoke location perms → launch → test "While using", "Deny once", and "Don't ask again" | App never crashes; denied state falls back to Surabaya default (`-7.2575, 112.7521`) with clear status | P0 |
| QA-F3-02 | Ambient Light hysteresis (`<10 / >80 Lux`) | Cover light sensor (`< 10 Lux`) then shine light (`> 80 Lux`), also hover around `30–50 Lux` | Switches Dark below 10 Lux and Light above 80 Lux; **no flickering/looping** in deadband `10–80 Lux` | P0 |
| QA-F3-03 | Lux feeds AI context | Cover sensor (`< 10 Lux`), switch to Mood tab and analyze | `ambientLux` propagated to `SantapRepository` / `SantapAiEngine` context without crash | P1 |
| QA-F3-04 | Sensor lifecycle cleanup on pause | Open Sensor Dashboard, press Home, inspect battery/logcat (`dumpsys sensorservice`) | Active listeners unregistered in `onPause()`; no continuous callbacks in background | P0 |
| QA-F3-05 | Missing sensor resilience | Test on emulator or device lacking `TYPE_LIGHT` / `TYPE_MAGNETIC_FIELD` | Shows `"Sensor tidak tersedia"` / graceful N/A badge; zero `NullPointerException` | P0 |

## 5. Fitur 4 & 5 — Favorites, History, Vibe Tags & Profile (`FavoriteHistoryFragment`, `ProfileSettingsFragment`)
| ID | Scenario | Steps / Input | Expected Result | Priority |
|---|---|---|---|---|
| QA-F4-01 | Favorite toggle persistence | Bookmark 2 POIs, kill & relaunch app | Bookmarked POIs remain in Favorites tab; unfavoriting removes cleanly | P0 |
| QA-F4-02 | AI History badges | Trigger ML Kaggle, Offline, and Shake recommendations, inspect History tab | Each entry displays accurate timestamp, prompt/emoji, and source badge | P1 |
| QA-F4-03 | Custom Vibe Tags feedback loop | Add custom vibe tags via `dialog_vibe_tags.xml`, rerun matching Mood analysis | Matching places gain score boost in `ContextFusionScorer` and persist after relaunch | P1 |
| QA-F5-01 | Profile edit & credentials | Edit username (`dialog_edit_username.xml`) & credentials (`dialog_change_credentials.xml`) | Updated values persist after relaunch; logout returns cleanly to `LoginActivity` | P1 |

## 6. Cross-Cutting Android Matrix (Rotation, Dark Mode, Memory & Permissions)
| ID | Scenario | Condition | Expected Result | Priority |
|---|---|---|---|---|
| QA-XC-01 | Orientation change | Rotate Portrait ↔ Landscape on Mood, Map, Sensor, Detail screens | No crash, no lost RecyclerView data, no duplicate API call | P1 |
| QA-XC-02 | Dark Mode & Contrast | Switch system/auto Dark Mode (`values-night/`) across all 5 tabs + dialogs | All text, chips, badges, and dialog inputs remain readable (no white-on-white / dark-on-dark) | P1 |
| QA-XC-03 | Back-stack & rapid tab switching | Rapidly tap BottomNav tabs 10× and press system Back | No Fragment transaction crash, no overlapping views, predictable exit behavior | P1 |
| QA-XC-04 | Low-network / captive portal | Connect to slow/throttled Wi-Fi with dropped packets | Gemini/Open-Meteo/OSRM time out within bounded window and fall back cleanly | P0 |
