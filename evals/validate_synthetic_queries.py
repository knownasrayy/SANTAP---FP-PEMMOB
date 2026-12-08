import json
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent
tuples_data = json.loads((ROOT / "tuples.json").read_text(encoding="utf-8"))
queries = json.loads((ROOT / "synthetic_queries.json").read_text(encoding="utf-8"))

assert len(tuples_data["tuples"]) == 60, f"Expected 60 tuples, got {len(tuples_data['tuples'])}"
assert len(queries) == 60, f"Expected 60 queries, got {len(queries)}"

tuple_keys = set()
for t in tuples_data["tuples"]:
    k = (t["query_style"], t["emotional_need"], t["sensor_context"])
    assert k not in tuple_keys, f"Duplicate tuple found: {t['id']} -> {k}"
    tuple_keys.add(k)

# Check alignment between tuples.json and synthetic_queries.json
t_by_id = {t["id"]: t for t in tuples_data["tuples"]}
for q in queries:
    t = t_by_id[q["id"]]
    assert q["query_style"] == t["query_style"], f"Mismatch query_style on {q['id']}"
    assert q["emotional_need"] == t["emotional_need"], f"Mismatch emotional_need on {q['id']}"
    assert q["sensor_context"] == t["sensor_context"], f"Mismatch sensor_context on {q['id']}"

# Check lexical diversity across non-empty text queries
def tokenize(s):
    return set(re.findall(r"[a-z0-9]+", (s or "").lower()))

high_sim = []
non_empty = [q for q in queries if q["raw_text"].strip()]
for i in range(len(non_empty)):
    ti = tokenize(non_empty[i]["raw_text"])
    if not ti:
        continue
    for j in range(i + 1, len(non_empty)):
        tj = tokenize(non_empty[j]["raw_text"])
        if not tj:
            continue
        jaccard = len(ti & tj) / len(ti | tj)
        if jaccard >= 0.45:
            high_sim.append((non_empty[i]["id"], non_empty[j]["id"], round(jaccard, 3)))

print("Validation Summary (generate-synthetic-data Step 5):")
print(f"  Total unique tuples: {len(tuple_keys)}")
print(f"  Total synthetic queries: {len(queries)} (non-empty text: {len(non_empty)}, emoji-only/blank: {len(queries)-len(non_empty)})")
print("  query_style counts:", dict(Counter(q["query_style"] for q in queries)))
print("  emotional_need counts:", dict(Counter(q["emotional_need"] for q in queries)))
print("  sensor_context counts:", dict(Counter(q["sensor_context"] for q in queries)))
print(f"  High-overlap pairs (Jaccard >= 0.45): {len(high_sim)}", high_sim)
assert len(high_sim) == 0, f"Too similar query pairs found: {high_sim}"
print("QUALITY FILTER PASSED!")
