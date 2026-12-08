import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent
queries = json.loads((ROOT / "synthetic_queries.json").read_text(encoding="utf-8"))

lines = []
for q in queries:
    hist_joined = " || ".join(h.replace("\t", " ").replace("\n", " ") for h in q.get("conversation_history", []))
    cols = [
        q["id"],
        q["query_style"],
        q["emotional_need"],
        q["sensor_context"],
        q.get("selected_emoji", ""),
        q.get("raw_text", "").replace("\t", " ").replace("\n", " "),
        q.get("initial_food_pref", ""),
        str(q["user_lat"]),
        str(q["user_lon"]),
        str(q["weather_temp_c"]),
        "true" if q["is_raining"] else "false",
        "true" if q["is_day"] else "false",
        str(q["ambient_lux"]),
        q.get("personal_taste_summary", "").replace("\t", " ").replace("\n", " "),
        hist_joined,
        q.get("explicit_food_temp", ""),
        "true" if q.get("tight_budget", False) else "false",
    ]
    lines.append("\t".join(cols))

out_path = ROOT / "synthetic_queries.tsv"
out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(f"Wrote {len(lines)} rows to {out_path}")
