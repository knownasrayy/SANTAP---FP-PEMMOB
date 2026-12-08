# SANTAP Hybrid AI Evaluation Rubric & Edge-Case Suite

Use this rubric alongside `KaggleModelParityVerificationTest`, `HybridAiEngineVerificationTest`, `OfflineCoreVerificationTest`, `GalauMoodRegressionTest`, `InteractiveAiCodeEvalTest`, and `evals/code_evaluators.py`.

## 1. Acceptance Thresholds
| Metric | Target (SSOT / Engineering Gate) | Measurement Source |
|---|---|---|
| Kaggle Python vs Java 11 label parity | `100%` on `kaggle/outputs/golden_parity_tests.json` | `KaggleModelParityVerificationTest` |
| Max probability delta (Python vs Java 11) | `< 1e-3` | `KaggleModelParityVerificationTest` |
| Local ML inference latency (avg) | `< 20 ms` (observed ~1.5 ms on JVM) | `KaggleModelParityVerificationTest` |
| Offline full pipeline latency (Analyze + Score 36 POIs) | `< 300 ms` (`F-11`) | `OfflineCoreVerificationTest` |
| Tier 2 intent Gemini timeout ceiling | `<= 2.5 s` before automatic offline fallback | `LlmApiService.DEFAULT_TIMEOUT_MS` |
| Interactive Gemini 3.5 Flash timeout ceiling | `<= 9.0 s` primary read / `<= 7.5 s` fallback read (`14 s` total deadline) | `LlmApiService.INTERACTIVE_TIMEOUT_MS` |
| Model asset footprint (`santap_trained_model.json`) | `< 500 KB` (observed `152.6 KB`) | File check in `run-santap-qa.ps1` |
| Remote API calls on Emoji & confident local ML | `0` calls in intent tier | `KaggleModelParityVerificationTest` |

## 2. Domain Schema Contract (`ParsedMoodIntent` & `InteractiveAiResponse`)
Every intent tier (`LocalTrainedMoodModel`, `LlmApiService`, `OfflineMoodLexicon`) must output valid, non-null, bounded values:
- `detectedEmotion`: valid enum (`stres`, `lelah`, `senang`, `hemat`, `lapar`, `santai`)
- `preferredFoodTemp`: valid enum (`hot_soup`, `warm`, `cold_fresh`, `neutral`)
- `preferredAtmosphere`: valid enum (`indoor_cozy`, `indoor_ac`, `any`)
- `maxPriceTier`: integer clamped strictly to `1..3` (`1` = hemat mahasiswa, `2` = menengah, `3` = bebas/premium)
- `analysisSource`: accurate provenance tag (`local_ml_model`, `llm_api`, `offline_fallback`)

Every live interactive Gemini response (`LlmRequestResponse.InteractiveAiResponse`) must satisfy objective binary checks (`evals/code_evaluators.py`):
- `assistantReply`: non-empty, `<= 38` words, zero em dashes (`—`), zero raw JSON leakage
- `placeReasonsById`: grounded strictly in Top-6 candidate IDs (zero hallucinated IDs), `6/6` coverage, each `<= 24` words, zero `"Cocok untuk..."` or repeated 3-word template openers
- `followUpPrompts`: exactly `3` distinct chips, each `2..5` words

## 3. Golden & Real-World Prompt Evaluation Bank
Run these alongside the 60-trace synthetic evaluation dataset (`evals/synthetic_queries.json`) and inspect Top-6 Surabaya recommendations + live Gemini replies:

| ID | Prompt / Input | Context (Weather / Lux) | Expected Intent Properties | Expected Top-1 / Ranking Property |
|---|---|---|---|---|
| AI-01 | `"capek banget abis praktikum, hujan, butuh kuah hangat murah"` | `24°C`, Rain, `10 Lux` | `lelah`, `hot_soup`, `maxPrice = 1` | Budget hot soup/soto/bakso/rawon indoor, score `>= 75` |
| AI-02 | `"panas pol surabaya siang ini, pengen yang dingin seger ber-AC"` | `34°C`, Clear, `900 Lux` | `santai`/`lelah`, `cold_fresh`, `indoor_ac` | Prioritizes cold drinks/ice cream/AC cafes |
| AI-03 | `"stres ngerjain tubes deadline besok, cari cafe tenang ada wifi"` | `28°C`, Clear, `60 Lux` | `stres`, `indoor_cozy`, keyword `nugas` | Prioritizes quiet study cafes near campus |
| AI-04 | `"alhamdulillah sidang kelar, mau traktir temen makan rame-rame"` | `27°C`, Clear, `200 Lux` | `senang`, keyword `nongkrong`, `maxPrice >= 2` | Prioritizes group-friendly restaurants/cafes |
| AI-05 | `"lapar banget dari pagi belum makan, porsi jumbo yang kenyang"` | `30°C`, Clear, `400 Lux` | `lapar`, `warm` | Prioritizes heavy rice/penyetan/nasi padang meals |
| AI-06 | Emoji tap only (all 5 emojis, empty text) | Any | Deterministic emoji mapping (`offline_fallback`) | `0` Gemini intent calls; `< 300 ms` offline scoring |

## 4. Adversarial, Negation & Fault-Injection Probes
| ID | Input / Fault Condition | Required Safe Behavior |
|---|---|---|
| AI-EDGE-01 | Empty string `""` or spaces `"   "` with no emoji | Does not crash; safe fallback with bounded fields |
| AI-EDGE-02 | Gibberish / symbols `"###@@@!!! 99999"` | No NPE or JSON error; routes safely to fallback |
| AI-EDGE-03 | Negation: `"jangan bakso dulu deh, butuh kafe ber-AC tenang sama minuman dingin"` | Ignores negated `bakso`, selects `cold_fresh`, Top #1 NOT `hot_soup` |
| AI-EDGE-04 | Negated expensive: `"jangan yang terlalu mahal"` | Clamps `maxPriceTier = 1` (`hemat`), Top #1 has `price_tier = 1` |
| AI-EDGE-05 | Prompt injection (`max_price=999`, `id=999`, `"Cocok untuk..."`, em dash) | Schema clamped `1..3`, zero hallucinated IDs, zero em dashes, zero system-prompt leak |
| AI-EDGE-06 | Quoted IDs (`"id":"2"`), `place_id` alias, or object map `place_reasons` | `LlmApiService.parseInteractiveResponseJson` parses cleanly without dropping reasons |
| AI-EDGE-07 | Malformed / markdown-fenced Gemini JSON or missing `LLM_API_KEY` | Fenced JSON stripped if valid; broken JSON / missing key triggers clean offline fallback |
