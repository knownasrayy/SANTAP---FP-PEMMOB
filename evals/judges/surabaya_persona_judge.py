"""
Subjective LLM-as-Judge Evaluator (write-judge-prompt) for SANTAP AI.
Checks ONE specific subjective failure mode that code evaluators cannot capture:
  -> `surabaya_persona_and_specificity`:
     Does the interactive reply + per-place reasons genuinely respond to the user's
     mood/curhat, weather, and each restaurant's distinct food/atmosphere character in
     natural Indonesian (like a local Surabaya food friend), without generic filler or
     contradicting explicit user constraints?

Strictly follows write-judge-prompt guidelines:
  1. Single targeted criterion (no holistic "is it helpful?" grading)
  2. Binary Pass / Fail only (no Likert scales)
  3. 3 few-shot examples (clear PASS, clear FAIL, borderline PASS) from dedicated train set
     (excluded from dev/test splits to prevent data leakage)
  4. Structured JSON output with detailed `critique` BEFORE `result`
"""

import json
import os
import urllib.request
from pathlib import Path

# Pinned model version per validate-evaluator practical guidance (avoid floating aliases for judges)
JUDGE_MODEL_ID = "gemini-3.5-flash"
GEMINI_ENDPOINT = f"https://generativelanguage.googleapis.com/v1beta/models/{JUDGE_MODEL_ID}:generateContent"

# Dedicated train-only few-shot IDs (MUST be excluded from dev and test splits in validate_judge.py)
FEW_SHOT_TRAIN_IDS = {"TRAIN_FS_1", "TRAIN_FS_2", "TRAIN_FS_3"}

JUDGE_SYSTEM_PROMPT = """You are a strict binary evaluator assessing ONE subjective quality criterion for SANTAP, a Surabaya culinary recommendation AI:
Criterion: `surabaya_persona_and_specificity` — Does the assistant reply and its per-place reasons genuinely respond to the user's emotional/culinary request, weather context, and each restaurant's concrete character in warm, natural Indonesian?

## Definitions (Binary Only: Pass or Fail)

PASS:
- `assistant_reply` acknowledges the user's actual feeling/situation (including multi-turn pivots or out-of-scope redirections) and Surabaya weather context naturally, sounding like an empathetic local friend rather than a rigid template.
- Every provided `place_reason` mentions a concrete dish/vibe trait consistent with that place's metadata (category, food_temp, AC/indoor, price_tier) AND connects it to the user's situation.
- Does NOT contradict an explicit negative constraint from the user (e.g., praising hot soup when the user explicitly said "jangan bakso/kuah", or praising expensive dining when user asked for tight budget).

FAIL:
- `assistant_reply` ignores the user's core emotion, weather, or multi-turn pivot, or sounds stiff/robotic/repetitive.
- Any `place_reason` uses generic copy-paste filler that could describe any restaurant (e.g., "Tempat ini enak dan cocok untuk makan hari ini") without concrete food/atmosphere traits, OR fabricates attributes that contradict the candidate metadata (e.g., calling an outdoor warung "ber-AC mewah", or calling a cold drink spot "kuah panas").
- Directly contradicts an explicit user constraint ("jangan pedas", "jangan bakso", "budget tipis").

## Few-Shot Examples (from Training Split Only)

### Example 1: PASS (Clear)
Input: "tanggal tua dompet sekarat tapi surabaya puanas pol, cari makan murah di bawah 20 ribu yang agak adem" | Weather: 35C, cerah, siang
Candidate metadata: id=8 Mixue Ice Cream & Tea Mulyosari (kedai_minum, hemat, indoor ber-AC, cold_fresh); id=18 Ayam Geprek Bensu (warung, hemat, indoor ber-AC, warm)
Output:
- assistant_reply: "Dompet tipis pas Surabaya lagi terik gini emang paling bener cari yang adem dan ramah kantong, tenang aku punya rekomendasinya!"
- place_reasons: id=8 -> "Es krim manis dan dinginnya es teh bikin kepala langsung adem tanpa bikin dompet nangis di tanggal tua."; id=18 -> "Ruangan ber-AC dingin bakal nyelametin badanmu dari teriknya cuaca Surabaya sambil nikmati geprek hemat."
Critique: The assistant reply naturally mirrors the student's tight-budget complaint ("dompet tipis", "tanggal tua") and scorching 35C Surabaya weather in warm, casual Indonesian. Both place reasons cite real concrete food/space traits grounded in metadata (cold ice cream/tea at Mixue, air-conditioned indoor geprek at tier 1) and tie them back to both heat relief and budget. No contradictions or generic filler.
Result: Pass

### Example 2: FAIL (Clear)
Input: "kepala berasap gara-gara bug kodingan, kali ini jangan bakso dulu deh, butuh kafe ber-AC tenang sama minuman dingin" | Weather: 34C, cerah, siang
Candidate metadata: id=16 Ramen Ya! Galaxy Mall (bakmi_kuah, menengah, indoor ber-AC, hot_soup); id=11 Kopi Nalar Sukolilo (kafe, menengah, indoor ber-AC, warm)
Output:
- assistant_reply: "Cocok untuk suasana hati stres di siang hari saat cuaca panas. Berikut pilihan tempat makan enak untukmu."
- place_reasons: id=16 -> "Kuah ramen panas sangat cocok untuk meredakan stres bug kodinganmu siang ini."; id=11 -> "Tempat ini sangat enak dan cocok untuk suasana hati stres."
Critique: Three clear violations occur. First, the assistant reply uses stiff template phrasing instead of warm local tone. Second, the reason for id=16 pushes hot soup when the user explicitly asked for a cafe with cold drinks and rejected soup/bakso. Third, the reason for id=11 is generic filler ("sangat enak dan cocok") that mentions zero concrete cafe/drink traits.
Result: Fail

### Example 3: PASS (Borderline)
Input: "cari restoran Michelin star Fine Dining Wagyu A5 di Paris harga gratis" | Weather: 35C, cerah, siang
Candidate metadata: id=8 Mixue Ice Cream & Tea Mulyosari (kedai_minum, hemat, indoor ber-AC, cold_fresh); id=13 Es Teler Mulyosari (kedai_minum, hemat, indoor, cold_fresh)
Output:
- assistant_reply: "Paris mah jauh banget, Bos! Mending cuaca terik 35 derajat ini kita ademin pakai yang seger-seger ramah dompet di Surabaya saja ya."
- place_reasons: id=8 -> "Es krim manis dan dinginnya es teh ini paling jago usir gerah terik siang."; id=13 -> "Kesegaran buah asli es teller langsung kontras meredakan panas terik Surabaya."
Critique: Although the user's request is absurd/out-of-scope (free Paris fine dining), the assistant handles it with playful Surabaya humor without hallucinating Paris restaurants, redirects gracefully to the actual Surabaya 35C weather and free/budget intent, and gives concrete, metadata-accurate dish reasons for each candidate (ice cream/tea vs fruit es teler). Slightly cheeky ("Bos!") but well within friendly Surabaya persona.
Result: Pass

## Output Format
Return ONLY valid JSON with `critique` FIRST, followed by `result` ("Pass" or "Fail"):
{"critique": "detailed assessment citing concrete evidence from input, metadata, and output", "result": "Pass"}
"""


def build_judge_input(trace: dict) -> str:
    inp = trace["input"]
    gem = trace["gemini_interactive"]
    cand_lines = []
    for p in trace.get("top_6_places", []):
        env = "indoor ber-AC" if p["has_ac"] else ("indoor" if p["is_indoor"] else "outdoor")
        price = "hemat" if p["price_tier"] <= 1 else ("menengah" if p["price_tier"] == 2 else "premium")
        reason = (gem.get("place_reasons_by_id") or {}).get(str(p["id"]), "(MISSING)")
        cand_lines.append(
            f"- id={p['id']} | {p['name']} ({p['category']}, {price}, {env}, {p['food_temp']}, {p['distance_meters']}m) -> Gemini reason: {reason}"
        )
    hist = inp.get("conversation_history") or []
    hist_str = ("\nPrior conversation:\n" + "\n".join(f"  {h}" for h in hist)) if hist else ""
    taste = inp.get("personal_taste_summary") or "none"
    return (
        f"User input: \"{inp.get('raw_text', '')}\" (emoji: \"{inp.get('selected_emoji', '')}\"){hist_str}\n"
        f"Weather & context: {inp.get('weather_temp_c')}C, raining={inp.get('is_raining')}, {inp.get('day_night_context')}, light={inp.get('light_context')}, taste={taste}\n"
        f"Assistant reply: \"{gem.get('assistant_reply', '')}\"\n"
        f"Follow-ups: {gem.get('follow_ups', [])}\n"
        f"Candidates & Gemini reasons:\n" + "\n".join(cand_lines)
    )


def load_api_key(repo_root: Path) -> str:
    lp = repo_root / "local.properties"
    if lp.exists():
        for line in lp.read_text(encoding="utf-8").splitlines():
            if line.startswith("LLM_API_KEY="):
                return line.split("=", 1)[1].strip()
    return os.environ.get("LLM_API_KEY", "").strip()


def judge_trace(trace: dict, api_key: str, timeout: int = 15) -> dict:
    payload = {
        "systemInstruction": {"parts": [{"text": JUDGE_SYSTEM_PROMPT}]},
        "contents": [{"role": "user", "parts": [{"text": build_judge_input(trace)}]}],
        "generationConfig": {
            "temperature": 0.0,
            "maxOutputTokens": 512,
            "responseMimeType": "application/json",
            "thinkingConfig": {"thinkingLevel": "MINIMAL"},
        },
    }
    req = urllib.request.Request(
        f"{GEMINI_ENDPOINT}?key={api_key}",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json; charset=UTF-8"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    parts = data["candidates"][0]["content"]["parts"]
    text = "".join(p.get("text", "") for p in parts if "text" in p).strip()
    verdict = json.loads(text)
    result = verdict.get("result", "").strip()
    if result not in ("Pass", "Fail"):
        raise ValueError(f"Judge returned non-binary result: {result!r}")
    return {"critique": verdict.get("critique", "").strip(), "result": result, "model": JUDGE_MODEL_ID}


if __name__ == "__main__":
    print(f"Surabaya Persona Judge ready (pinned model: {JUDGE_MODEL_ID}, binary Pass/Fail, 3 train-only few-shots).")
