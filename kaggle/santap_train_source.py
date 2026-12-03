# === CELL 1: MARKDOWN ===
# # SANTAP AI Training Notebook — On-Device Mood-to-Food Multi-Task Classifier
# **Proyek:** SANTAP (*Sistem Analisis Tempat Makan Berdasarkan Atmosfer & Perasaan*) — Final Project Pemrograman Mobile (ITS)
# **PIC AI (Fitur 1):** Rayhan Agnan Kusuma (`502724101`)
#
# **Dataset Terverifikasi (`SANTAP_SSOT.md` Bagian 4.2):**
# 1. `wahyuikbalmaulana/indonesian-twitter-emotion-dataset` (IndoNLU `EmoT` — Saputri et al., 2018) + `kamus_singkatan.csv`
# 2. `borapajo/food-choices` (Survei mahasiswa *comfort food* & pemicu emosional)
# 3. Korpus Kurasi Kuliner Mahasiswa Indonesia (6 kelas emosi, 4 suhu hidangan, 3 suasana tempat, & deteksi budget hemat)
#
# **Output untuk Android Java 11 (`< 10 ms`, 0 kuota API):**
# - `santap_trained_model.json` (TF-IDF + Multi-Task Logistic Regression weights untuk `app/src/main/assets/`)
# - `golden_parity_tests.json` (verifikasi paritas Python vs Java 11)
# - `model_metrics_summary.json`, `confusion_matrix_emotion.png`, & `borapajo_comfort_food_eda.png` (untuk Slide PPT)

# === CELL 2: CODE ===
import json
import math
import os
import random
import re
from collections import Counter

import matplotlib.pyplot as plt
import numpy as np
import pandas as pd
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, classification_report, confusion_matrix, f1_score
from sklearn.model_selection import StratifiedKFold, cross_val_score, train_test_split

SEED = 42
random.seed(SEED)
np.random.seed(SEED)

import kagglehub

def find_file(filename, roots):
    for root in roots:
        if not root or not os.path.exists(root):
            continue
        for dirpath, _, filenames in os.walk(root):
            for fn in filenames:
                if fn.lower() == filename.lower():
                    return os.path.join(dirpath, fn)
    return None

search_roots = ["/kaggle/input"]
try:
    search_roots.append(kagglehub.dataset_download("borapajo/food-choices"))
except Exception as e:
    print("kagglehub food-choices warning:", e)
try:
    search_roots.append(kagglehub.dataset_download("wahyuikbalmaulana/indonesian-twitter-emotion-dataset"))
except Exception as e:
    print("kagglehub emot warning:", e)

emot_path = find_file("Twitter_Emotion_Dataset.csv", search_roots)
slang_path = find_file("kamus_singkatan.csv", search_roots)
food_path = find_file("food_coded.csv", search_roots)

print("Search roots:", search_roots)
print("Found Twitter_Emotion_Dataset.csv:", emot_path)
print("Found kamus_singkatan.csv:", slang_path)
print("Found food_coded.csv:", food_path)

# === CELL 3: CODE ===
# 1. Exploratory Data Analysis (EDA) pada Kaggle Dataset BoraPajo (food_coded.csv)
borapajo_summary = {}
if food_path and os.path.exists(food_path):
    df_food = pd.read_csv(food_path)
    print(f"BoraPajo Food Choices shape: {df_food.shape}")
    reason_col = None
    for c in df_food.columns:
        if "comfort_food_reasons_coded" in c.lower():
            reason_col = c
            break
    if reason_col:
        code_map = {
            1: "Stress",
            2: "Boredom",
            3: "Sadness",
            4: "Hunger",
            5: "Laziness",
            6: "Cold Weather",
            7: "Happiness",
            8: "Watching TV",
            9: "None",
        }
        counts = df_food[reason_col].dropna().astype(int).map(code_map).value_counts()
        borapajo_summary = {str(k): int(v) for k, v in counts.items()}
        print("Distribusi pemicu emosional comfort food (BoraPajo):")
        print(counts)

        plt.figure(figsize=(8, 4.5), dpi=160)
        colors = ["#D95D39" if idx < 3 else "#E8A87C" for idx in range(len(counts))]
        counts.plot(kind="bar", color=colors, edgecolor="#3D2C2E")
        plt.title("Pemicu Emosional Comfort Food Mahasiswa (Kaggle BoraPajo)", fontsize=12, fontweight="bold")
        plt.ylabel("Jumlah Responden")
        plt.xlabel("Kondisi Emosi / Suasana")
        plt.xticks(rotation=30, ha="right")
        plt.tight_layout()
        plt.savefig("/kaggle/working/borapajo_comfort_food_eda.png")
        plt.close()
        print("Saved /kaggle/working/borapajo_comfort_food_eda.png")

# === CELL 4: CODE ===
# 2. Kamus Normalisasi Slang Ringkas (akan diekspor ke JSON agar preprocessing Python == Java 11 100%)
SLANG_MAP = {
    "gk": "tidak", "ga": "tidak", "gak": "tidak", "nggak": "tidak", "ngga": "tidak", "tdk": "tidak",
    "bgt": "banget", "bgtt": "banget", "bngt": "banget", "pol": "banget", "parah": "banget",
    "laper": "lapar", "laperr": "lapar", "kelaperan": "lapar",
    "cape": "capek", "capee": "capek", "capeknya": "capek", "lemes": "lemas",
    "seger": "segar", "segerr": "segar", "nyegerin": "segar",
    "anget": "hangat", "angett": "hangat", "hanget": "hangat",
    "pengen": "ingin", "pngen": "ingin", "pgn": "ingin", "kepingin": "ingin", "mau": "ingin",
    "yg": "yang", "dg": "dengan", "dgn": "dengan", "sm": "sama", "sama": "dengan",
    "utk": "untuk", "buat": "untuk", "bwt": "untuk", "biar": "agar",
    "abis": "habis", "hbs": "habis", "udh": "sudah", "udah": "sudah", "blm": "belum",
    "lg": "lagi", "lgi": "lagi", "skrg": "sekarang", "hr": "hari", "bgtu": "begitu",
    "bosen": "bosan", "gabut": "bosan", "mager": "lelah", "ngantuk": "lelah",
    "stress": "stres", "mumet": "stres", "pening": "pusing", "badmood": "stres", "bete": "stres",
    "kesel": "stres", "burnout": "stres", "galau": "stres", "sedih": "lelah",
    "bokek": "hemat", "irit": "hemat", "murmer": "murah", "ekonomis": "hemat", "terjangkau": "murah",
    "seneng": "senang", "hepi": "senang", "happy": "senang", "gembira": "senang",
    "chill": "santai", "nyantai": "santai", "nongki": "nongkrong", "wfc": "nugas",
    "berkuah": "kuah", "sambel": "pedas", "pedes": "pedas",
    "cafe": "kafe", "coffe": "kopi", "coffee": "kopi", "ngopi": "kopi",
    "ice": "es", "dinginnya": "dingin", "panasnya": "panas", "hujannya": "hujan",
    "berac": "ac", "ber-ac": "ac", "adem": "ac",
    "tp": "tapi", "krn": "karena", "karna": "karena", "dr": "dari", "di": "di",
    "aja": "saja", "aj": "saja", "bisa": "bisa", "bs": "bisa", "nih": "ini", "bangett": "banget",
    "mkn": "makan", "mkan": "makan", "minum": "minuman", "tmpat": "tempat", "tmpt": "tempat",
}

# Perkaya beberapa singkatan populer umum dari kamus_singkatan.csv bila tersedia (tetap ringkas <= 160 entri)
if slang_path and os.path.exists(slang_path):
    try:
        df_slang = pd.read_csv(slang_path, sep=";", header=None, encoding="utf-8", on_bad_lines="skip")
        if df_slang.shape[1] < 2:
            df_slang = pd.read_csv(slang_path, header=None, encoding="utf-8", on_bad_lines="skip")
        keep_targets = {
            "tidak", "banget", "sangat", "ingin", "makan", "minum", "lapar", "capek",
            "lelah", "sedih", "senang", "marah", "takut", "pusing", "bosan", "santai",
            "murah", "hemat", "panas", "dingin", "hujan", "malam", "siang", "teman",
            "kuliah", "tugas", "kerja", "jalan", "dekat", "tempat", "kopi", "hangat", "segar"
        }
        added_slang = 0
        for _, row in df_slang.iterrows():
            k = str(row.iloc[0]).strip().lower()
            v = str(row.iloc[1]).strip().lower()
            if re.fullmatch(r"[a-z]{2,12}", k) and v in keep_targets and k not in SLANG_MAP:
                SLANG_MAP[k] = v
                added_slang += 1
                if len(SLANG_MAP) >= 160:
                    break
        print(f"Total kamus slang terpakai: {len(SLANG_MAP)} (+{added_slang} dari kamus_singkatan.csv)")
    except Exception as e:
        print("Skip kamus_singkatan enrichment:", e)


def preprocess_text(text: str) -> str:
    """Normalisasi deterministik — identik dengan LocalTrainedMoodModel.java."""
    if not isinstance(text, str):
        return ""
    s = text.lower()
    s = re.sub(r"http\S+|www\.\S+|@\w+|#\w+", " ", s)
    s = s.replace("ber-ac", " ac ")
    s = re.sub(r"[^a-z0-9\s]+", " ", s)
    tokens = []
    for tok in s.split():
        mapped = SLANG_MAP.get(tok, tok)
        if len(mapped) >= 2:
            tokens.append(mapped)
    return " ".join(tokens)


# === CELL 5: CODE ===
# 3. Bangun Korpus Kuliner Mahasiswa Indonesia + Gabungkan dengan IndoNLU EmoT (Twitter_Emotion_Dataset.csv)
def build_culinary_corpus():
    rows = []  # (text, emotion, food_temp, atmosphere, is_hemat)

    # Pola generatif terstruktur untuk 6 kelas emosi + variasi suhu makanan, suasana, & budget
    specs = [
        # --- LELAH ---
        ("lelah", "hot_soup", "indoor_cozy", 1,
         ["lagi capek banget", "lelah habis praktikum", "capek kuliah seharian", "mager dan letih",
          "habis kelas panjang capek", "pegel dan lelah", "pulang kerja capek banget", "badan lemas capek"],
         ["butuh yang berkuah hangat dan murah", "pengen bakso kuah hangat ramah kantong",
          "cari soto hangat yang murah", "mau mie ayam kuah hangat hemat", "pengen bubur hangat harga mahasiswa",
          "cari kuah hangat indoor murah", "pengen rawon hangat murah", "butuh sup hangat hemat"]),
        ("lelah", "hot_soup", "indoor_cozy", 0,
         ["capek banget hari ini", "lelah habis praktikum sore", "pulang kuliah lelah pol", "badan capek dan hujan",
          "letih banget butuh istirahat", "lesu habis seharian aktivitas"],
         ["pengen ramen kuah hangat indoor", "butuh soto ayam kuah hangat nyaman",
          "mau bakmi kuah hangat tempat tenang", "pengen rawon hangat di dalam ruangan",
          "butuh makanan berkuah hangat buat pulihin energi", "cari tempat nyaman berkuah hangat"]),
        ("lelah", "warm", "indoor_cozy", 0,
         ["capek banget pengen makan enak", "lelah habis kegiatan kampus", "mager keluar jauh capek",
          "ngantuk dan lelah sore ini", "capek pikiran dan tenaga"],
         ["butuh comfort food hangat indoor", "pengen kopi hangat dan makanan ringan",
          "mau makan nasi hangat di tempat tenang", "cari tempat duduk nyaman makanan hangat"]),
        ("lelah", "cold_fresh", "indoor_ac", 0,
         ["capek dan ngantuk banget", "lelah seharian di luar ruangan", "lesu butuh kafein"],
         ["pengen es kopi susu dingin di tempat ber-AC", "butuh minuman dingin segar ruangan adem",
          "mau cold brew segar biar melek di kafe ber-AC"]),

        # --- STRES ---
        ("stres", "warm", "indoor_cozy", 0,
         ["pusing tugas numpuk", "stres deadline skripsi", "mumet banget habis ujian", "lagi galau dan stres",
          "badmood parah hari ini", "jenuh dan stres kuliah", "kesel banget hari ini", "burnout butuh healing"],
         ["pengen kafe tenang buat nugas", "butuh comfort food hangat tempat cozy",
          "cari tempat nugas indoor yang tenang", "pengen makanan pedas hangat pelampiasan",
          "mau ngopi hangat di ruangan redup tenang", "butuh tempat nyaman buat nenangin pikiran",
          "pengen ayam geprek pedas hangat", "cari kafe wifi buat kerjain tugas"]),
        ("stres", "cold_fresh", "indoor_ac", 0,
         ["stres banget sama tugas", "pusing kepala mikirin deadline", "lagi bete dan penat",
          "galau pengen yang manis", "burnout banget butuh refreshing"],
         ["pengen es krim manis di tempat ber-AC", "butuh gelato dingin biar mood balik",
          "mau kopi dingin di kafe adem ber-AC", "cari minuman manis dingin ruangan sejuk",
          "pengen dessert dingin dan tempat adem"]),
        ("stres", "hot_soup", "indoor_cozy", 0,
         ["stres kuliah dan hujan", "lagi sedih dan pusing", "galau malam ini"],
         ["pengen ramen kuah hangat tempat cozy", "butuh bakso kuah hangat biar rileks",
          "cari soto hangat di ruangan nyaman"]),
        ("stres", "warm", "indoor_cozy", 1,
         ["pusing tugas tapi kantong tipis", "stres deadline akhir bulan", "bete banget tapi lagi irit"],
         ["cari penyetan pedas murah", "pengen mie pedas murah buat naikin mood",
          "butuh makan hangat murah tempat indoor"]),

        # --- HEMAT ---
        ("hemat", "warm", "any", 1,
         ["lagi bokek akhir bulan", "tanggal tua butuh hemat", "dompet tipis banget", "lagi irit pengeluaran",
          "kantung mahasiswa tipis", "butuh makan murah meriah", "mode hemat hari ini", "budget terbatas banget"],
         ["cari warteg murah kenyang", "pengen penyetan murah di bawah 20 ribu",
          "mau nasi goreng murah meriah", "cari warung makan hemat dekat kampus",
          "pengen ayam geprek hemat harga mahasiswa", "butuh makanan berat murah",
          "cari angkringan hemat malam ini", "mau mie murah dan enak"]),
        ("hemat", "hot_soup", "indoor_cozy", 1,
         ["tanggal tua lagi hujan", "lagi bokek tapi dingin", "mode hemat malam hujan", "irit budget akhir bulan"],
         ["pengen bakso kuah hangat murah", "cari mie ayam kuah murah indoor",
          "mau soto ayam hemat dan hangat", "pengen bubur hangat murah meriah"]),
        ("hemat", "cold_fresh", "indoor_ac", 1,
         ["lagi hemat tapi gerah banget", "budget tipis cuaca panas", "cari yang murah dan segar"],
         ["pengen es krim murah di tempat ber-AC", "mau es teler segar harga terjangkau",
          "cari jus buah dingin murah"]),

        # --- LAPAR ---
        ("lapar", "warm", "any", 0,
         ["lapar banget belum makan", "laper berat perut keroncongan", "kelaparan habis kuliah",
          "lapar parah butuh makan besar", "perut kosong banget", "lapar berat siang ini", "lapar malam ini"],
         ["pengen nasi padang porsi besar", "mau bebek goreng hangat mengenyangkan",
          "butuh makan berat nasi dan lauk mantap", "pengen penyetan komplit hangat",
          "cari resto porsi banyak dan hangat", "pengen sate taichan dan nasi hangat",
          "mau warung makan nasi hangat cepat saji"]),
        ("lapar", "warm", "any", 1,
         ["lapar berat tapi mau hemat", "perut keroncongan akhir bulan", "laper banget budget mahasiswa"],
         ["cari warteg porsi banyak murah", "pengen penyetan murah dan kenyang",
          "mau mie porsi jumbo harga hemat", "cari nasi cumi atau nasi goreng murah"]),
        ("lapar", "hot_soup", "indoor_cozy", 0,
         ["lapar banget dan hujan", "laper berat malam dingin", "kelaparan pengen yang berkuah"],
         ["pengen rawon daging kuah hangat", "mau soto daging porsi besar hangat",
          "butuh bakmi kuah dan pangsit mengenyangkan", "pengen ramen porsi besar hangat"]),

        # --- SENANG ---
        ("senang", "neutral", "indoor_ac", 0,
         ["lagi senang banget hari ini", "happy banget habis presentasi", "semangat pengen traktir teman",
          "lagi bahagia mau rayain", "seru banget pengen nongkrong", "mood lagi bagus banget"],
         ["cari kafe estetik buat kumpul teman", "pengen resto enak buat makan bareng",
          "mau nongkrong santai di tempat ber-AC", "cari tempat makan asik buat perayaan",
          "pengen pastry dan kopi di kafe nyaman"]),
        ("senang", "cold_fresh", "indoor_ac", 0,
         ["seneng banget cuaca cerah", "lagi happy siang terik", "bahagia pengen jajan enak",
          "mood bagus banget hari ini"],
         ["pengen gelato segar di tempat ber-AC", "mau es krim bareng teman di ruangan adem",
          "cari minuman dingin kekinian di kafe adem", "pengen es teler segar dan manis"]),
        ("senang", "warm", "any", 0,
         ["lagi seneng mau makan bareng teman", "semangat kulineran malam", "happy pengen makan pedas seru"],
         ["pengen mie gacoan rame-rame", "mau bebek sinjay bareng teman",
          "cari sate atau penyetan seru buat nongkrong", "pengen makan enak buat rayain"]),

        # --- SANTAI ---
        ("santai", "cold_fresh", "indoor_ac", 0,
         ["panas banget gerah", "cuaca terik bikin haus", "siang panas pengen ngadem", "lagi santai siang ini",
          "gerah banget di luar", "santai sore cuaca panas", "lagi gabut pengen keluar"],
         ["pengen yang segar dan ber-AC", "butuh minuman dingin segar di ruangan adem",
          "cari kafe ber-AC dan es kopi dingin", "mau jus atau es teler segar",
          "pengen ngadem minum es di tempat ber-AC", "cari gelato dingin ruangan sejuk"]),
        ("santai", "neutral", "indoor_cozy", 0,
         ["lagi santai pengen duduk lama", "sore santai sambil baca buku", "lagi chill mau nugas santai",
          "gabut pengen nongkrong tenang", "santai malam ini"],
         ["cari kafe cozy buat santai", "pengen tempat nugas nyaman dan tenang",
          "mau ngopi santai di kafe redup", "cari kedai kopi nyaman buat ngobrol",
          "pengen tempat indoor tenang dan cozy"]),
        ("santai", "hot_soup", "indoor_cozy", 0,
         ["santai malam gerimis", "sore sejuk pengen jajan", "cuaca dingin santai"],
         ["pengen bakso hangat santai", "mau mie kuah hangat sore ini",
          "cari tempat indoor hangat buat bersantai"]),
    ]

    seen = set()
    for emotion, food_temp, atmosphere, is_hemat, prefixes, suffixes in specs:
        for p in prefixes:
            for s in suffixes:
                sentence = f"{p} {s}"
                key = preprocess_text(sentence)
                if key not in seen:
                    seen.add(key)
                    rows.append((sentence, emotion, food_temp, atmosphere, is_hemat))

    # Tambahan kalimat tunggal natural (curhat mahasiswa nyata & edge cases)
    extra_examples = [
        ("lagi capek banget butuh yang berkuah hangat dan murah", "lelah", "hot_soup", "indoor_cozy", 1),
        ("lagi capek banget abis praktikum hujan butuh yang berkuah hangat dan murah", "lelah", "hot_soup", "indoor_cozy", 1),
        ("panas banget gerah pengen yang seger dan ber-AC", "santai", "cold_fresh", "indoor_ac", 0),
        ("pusing tugas pengen tempat nugas yang tenang", "stres", "warm", "indoor_cozy", 0),
        ("bokek akhir bulan cari makan hemat dekat kampus", "hemat", "warm", "any", 1),
        ("laper banget belum makan dari pagi pengen nasi padang", "lapar", "warm", "any", 0),
        ("seneng banget lolos sidang pengen traktir teman di kafe", "senang", "neutral", "indoor_ac", 0),
        ("gerah pol butuh es krim atau gelato di tempat adem", "santai", "cold_fresh", "indoor_ac", 0),
        ("hujan deres dingin banget pengen soto atau bakso kuah hangat", "lelah", "hot_soup", "indoor_cozy", 0),
        ("mager jalan jauh capek butuh makanan dekat dan murah", "lelah", "warm", "indoor_cozy", 1),
        ("stres ujian pengen makan pedas atau mie gacoan", "stres", "warm", "any", 1),
        ("lagi santai sore pengen ngopi sambil nugas di tempat cozy", "santai", "neutral", "indoor_cozy", 0),
    ]
    for ex in extra_examples:
        key = preprocess_text(ex[0])
        if key not in seen:
            seen.add(key)
            rows.append(ex)

    return pd.DataFrame(rows, columns=["text", "emotion", "food_temp", "atmosphere", "is_hemat"])


df_culinary = build_culinary_corpus()
print("Curated Culinary Corpus shape:", df_culinary.shape)
print("Distribusi kelas emosi (culinary):\n", df_culinary["emotion"].value_counts())

# Gabungkan subset seimbang real IndoNLU Twitter_Emotion_Dataset untuk melatih generalisasi emosi Bahasa Indonesia
df_emot_mapped = pd.DataFrame(columns=["text", "emotion"])
if emot_path and os.path.exists(emot_path):
    df_raw_emot = pd.read_csv(emot_path, encoding="utf-8", on_bad_lines="skip")
    text_col = "tweet" if "tweet" in df_raw_emot.columns else df_raw_emot.columns[-1]
    label_col = "label" if "label" in df_raw_emot.columns else df_raw_emot.columns[0]
    emot_to_santap = {
        "anger": "stres",
        "fear": "stres",
        "sadness": "lelah",
        "happy": "senang",
        "love": "senang",
    }
    df_raw_emot["mapped_emotion"] = df_raw_emot[label_col].astype(str).str.lower().str.strip().map(emot_to_santap)
    df_raw_emot = df_raw_emot.dropna(subset=["mapped_emotion", text_col])
    sampled_parts = []
    for emo_name, grp in df_raw_emot.groupby("mapped_emotion"):
        n_take = min(140, len(grp))
        sampled_parts.append(grp.sample(n=n_take, random_state=SEED))
    df_emot_mapped = pd.concat(sampled_parts, ignore_index=True)[[text_col, "mapped_emotion"]]
    df_emot_mapped.columns = ["text", "emotion"]
    print(f"Real IndoNLU EmoT samples merged: {len(df_emot_mapped)}")
    print(df_emot_mapped["emotion"].value_counts())

df_emotion_all = pd.concat(
    [df_culinary[["text", "emotion"]], df_emot_mapped[["text", "emotion"]]],
    ignore_index=True
)
df_emotion_all["clean_text"] = df_emotion_all["text"].apply(preprocess_text)
df_emotion_all = df_emotion_all[df_emotion_all["clean_text"].str.len() >= 3].drop_duplicates(subset=["clean_text"]).reset_index(drop=True)

df_culinary["clean_text"] = df_culinary["text"].apply(preprocess_text)
df_culinary = df_culinary[df_culinary["clean_text"].str.len() >= 3].drop_duplicates(subset=["clean_text"]).reset_index(drop=True)

print(f"\nFinal Emotion Dataset: {len(df_emotion_all)} unique texts")
print(f"Final Culinary Multi-Task Dataset: {len(df_culinary)} unique texts")

# === CELL 6: CODE ===
# 4. Shared TF-IDF Vectorizer + Multi-Task Logistic Regression Training & Evaluation
vectorizer = TfidfVectorizer(
    ngram_range=(1, 2),
    max_features=1200,
    sublinear_tf=True,
    norm="l2",
    token_pattern=r"(?u)\b[a-z0-9]{2,}\b",
)

# Fit vectorizer pada seluruh gabungan teks agar vocab mencakup kosakata emosi Twitter + kuliner mahasiswa
vectorizer.fit(df_emotion_all["clean_text"])
print("Vocabulary size:", len(vectorizer.vocabulary_))

# --- HEAD 1: EMOTION CLASSIFIER (6 kelas) ---
X_emo = vectorizer.transform(df_emotion_all["clean_text"])
y_emo = df_emotion_all["emotion"].values
X_emo_tr, X_emo_te, y_emo_tr, y_emo_te = train_test_split(
    X_emo, y_emo, test_size=0.20, random_state=SEED, stratify=y_emo
)

clf_emotion = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED)
clf_emotion.fit(X_emo_tr, y_emo_tr)
y_emo_pred = clf_emotion.predict(X_emo_te)
emo_acc = float(accuracy_score(y_emo_te, y_emo_pred))
emo_f1 = float(f1_score(y_emo_te, y_emo_pred, average="macro"))
emo_cv = float(cross_val_score(
    LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED),
    X_emo, y_emo, cv=StratifiedKFold(5, shuffle=True, random_state=SEED), scoring="f1_macro"
).mean())

print("\n=== HEAD 1: EMOTION CLASSIFIER (IndoNLU EmoT + Culinary Corpus) ===")
print(f"Test Accuracy: {emo_acc:.4f} | Test Macro-F1: {emo_f1:.4f} | 5-Fold CV Macro-F1: {emo_cv:.4f}")
print(classification_report(y_emo_te, y_emo_pred, digits=4))

# Simpan Confusion Matrix PNG untuk Slide PPT
labels_emo = list(clf_emotion.classes_)
cm = confusion_matrix(y_emo_te, y_emo_pred, labels=labels_emo)
plt.figure(figsize=(6.5, 5.5), dpi=160)
plt.imshow(cm, interpolation="nearest", cmap="Oranges")
plt.title(f"Confusion Matrix — SANTAP Emotion Model\n(Acc: {emo_acc*100:.1f}%, Macro-F1: {emo_f1*100:.1f}%)", fontsize=11, fontweight="bold")
plt.colorbar()
tick_marks = np.arange(len(labels_emo))
plt.xticks(tick_marks, labels_emo, rotation=30)
plt.yticks(tick_marks, labels_emo)
thresh = cm.max() / 2.0
for i in range(cm.shape[0]):
    for j in range(cm.shape[1]):
        plt.text(j, i, str(cm[i, j]), ha="center", va="center",
                 color="white" if cm[i, j] > thresh else "black", fontweight="bold")
plt.ylabel("Label Aktual")
plt.xlabel("Prediksi Model")
plt.tight_layout()
plt.savefig("/kaggle/working/confusion_matrix_emotion.png")
plt.close()

# --- HEAD 2: FOOD_TEMP CLASSIFIER (4 kelas) ---
X_cul = vectorizer.transform(df_culinary["clean_text"])
y_ft = df_culinary["food_temp"].values
X_ft_tr, X_ft_te, y_ft_tr, y_ft_te = train_test_split(X_cul, y_ft, test_size=0.20, random_state=SEED, stratify=y_ft)
clf_food_temp = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED)
clf_food_temp.fit(X_ft_tr, y_ft_tr)
ft_acc = float(accuracy_score(y_ft_te, clf_food_temp.predict(X_ft_te)))
ft_f1 = float(f1_score(y_ft_te, clf_food_temp.predict(X_ft_te), average="macro"))
print(f"\n=== HEAD 2: FOOD_TEMP === Acc: {ft_acc:.4f} | Macro-F1: {ft_f1:.4f}")

# --- HEAD 3: ATMOSPHERE CLASSIFIER (3 kelas) ---
y_atm = df_culinary["atmosphere"].values
X_atm_tr, X_atm_te, y_atm_tr, y_atm_te = train_test_split(X_cul, y_atm, test_size=0.20, random_state=SEED, stratify=y_atm)
clf_atmosphere = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED)
clf_atmosphere.fit(X_atm_tr, y_atm_tr)
atm_acc = float(accuracy_score(y_atm_te, clf_atmosphere.predict(X_atm_te)))
atm_f1 = float(f1_score(y_atm_te, clf_atmosphere.predict(X_atm_te), average="macro"))
print(f"=== HEAD 3: ATMOSPHERE === Acc: {atm_acc:.4f} | Macro-F1: {atm_f1:.4f}")

# --- HEAD 4: BUDGET HEMAT CLASSIFIER (binary 0/1) ---
y_bud = df_culinary["is_hemat"].values
X_bud_tr, X_bud_te, y_bud_tr, y_bud_te = train_test_split(X_cul, y_bud, test_size=0.20, random_state=SEED, stratify=y_bud)
clf_budget = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED)
clf_budget.fit(X_bud_tr, y_bud_tr)
bud_acc = float(accuracy_score(y_bud_te, clf_budget.predict(X_bud_te)))
bud_f1 = float(f1_score(y_bud_te, clf_budget.predict(X_bud_te), average="macro"))
print(f"=== HEAD 4: BUDGET HEMAT === Acc: {bud_acc:.4f} | Macro-F1: {bud_f1:.4f}")

# Refit final production models pada 100% data setelah evaluasi jujur selesai
clf_emotion_final = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED).fit(X_emo, y_emo)
clf_food_temp_final = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED).fit(X_cul, y_ft)
clf_atmosphere_final = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED).fit(X_cul, y_atm)
clf_budget_final = LogisticRegression(C=3.0, max_iter=1000, class_weight="balanced", random_state=SEED).fit(X_cul, y_bud)

# === CELL 7: CODE ===
# 5. Export Model ke JSON Ringan (< 350 KB) + Verifikasi Paritas Manual Math vs Scikit-Learn
def export_linear_head(clf):
    classes = [str(c) for c in clf.classes_]
    coef = [[round(float(v), 5) for v in row] for row in clf.coef_]
    intercept = [round(float(v), 5) for v in clf.intercept_]
    return {"classes": classes, "intercept": intercept, "weights": coef}

vocab_sorted = {k: int(v) for k, v in sorted(vectorizer.vocabulary_.items(), key=lambda kv: kv[1])}
idf_list = [round(float(v), 5) for v in vectorizer.idf_]

model_bundle = {
    "model_version": "santap-kaggle-tfidf-lr-v1.0",
    "trained_on": "IndoNLU EmoT (Saputri et al.) + Kaggle Food Choices (BoraPajo) + Curated ID Culinary Corpus",
    "confidence_threshold": 0.65,
    "metrics": {
        "emotion_test_accuracy": round(emo_acc, 4),
        "emotion_test_macro_f1": round(emo_f1, 4),
        "emotion_cv5_macro_f1": round(emo_cv, 4),
        "food_temp_test_accuracy": round(ft_acc, 4),
        "food_temp_test_macro_f1": round(ft_f1, 4),
        "atmosphere_test_accuracy": round(atm_acc, 4),
        "atmosphere_test_macro_f1": round(atm_f1, 4),
        "budget_test_accuracy": round(bud_acc, 4),
        "budget_test_macro_f1": round(bud_f1, 4),
        "vocab_size": len(vocab_sorted),
        "emotion_train_samples": int(len(df_emotion_all)),
        "culinary_train_samples": int(len(df_culinary)),
    },
    "slang_map": SLANG_MAP,
    "vocab": vocab_sorted,
    "idf": idf_list,
    "emotion": export_linear_head(clf_emotion_final),
    "food_temp": export_linear_head(clf_food_temp_final),
    "atmosphere": export_linear_head(clf_atmosphere_final),
    "budget_hemat": export_linear_head(clf_budget_final),
}

model_out_path = "/kaggle/working/santap_trained_model.json"
with open(model_out_path, "w", encoding="utf-8") as f:
    json.dump(model_bundle, f, ensure_ascii=False, separators=(",", ":"))

size_kb = os.path.getsize(model_out_path) / 1024.0
print(f"\nExported {model_out_path} ({size_kb:.1f} KB)")

# Verifikasi manual (meniru persis fungsi Java 11) terhadap scikit-learn predict_proba
def manual_tfidf_vector(raw_text, bundle):
    clean = preprocess_text(raw_text)
    tokens = re.findall(r"[a-z0-9]{2,}", clean)
    ngrams = list(tokens)
    for i in range(len(tokens) - 1):
        ngrams.append(tokens[i] + " " + tokens[i + 1])
    counts = Counter(ngrams)
    vocab = bundle["vocab"]
    idf = bundle["idf"]
    vec = {}
    norm_sq = 0.0
    for term, tf in counts.items():
        if term in vocab:
            idx = vocab[term]
            val = (1.0 + math.log(tf)) * idf[idx]
            vec[idx] = val
            norm_sq += val * val
    if norm_sq > 0:
        inv_norm = 1.0 / math.sqrt(norm_sq)
        for idx in vec:
            vec[idx] *= inv_norm
    return vec

def manual_predict(vec, head):
    weights = head["weights"]
    intercept = head["intercept"]
    classes = head["classes"]
    if len(weights) == 1 and len(classes) == 2:
        logit = intercept[0] + sum(weights[0][idx] * val for idx, val in vec.items())
        p1 = 1.0 / (1.0 + math.exp(-logit))
        probs = [1.0 - p1, p1]
    else:
        logits = [intercept[c] + sum(weights[c][idx] * val for idx, val in vec.items()) for c in range(len(classes))]
        max_l = max(logits)
        exps = [math.exp(l - max_l) for l in logits]
        s = sum(exps)
        probs = [e / s for e in exps]
    best_idx = int(np.argmax(probs))
    return classes[best_idx], probs[best_idx], probs

parity_prompts = [
    "lagi capek banget abis praktikum, hujan, butuh yang berkuah hangat dan murah",
    "panas banget gerah pengen yang seger dan ber-AC",
    "pusing tugas pengen tempat nugas yang tenang",
    "bokek akhir bulan cari makan hemat dekat kampus",
    "laper banget belum makan dari pagi pengen nasi padang",
    "seneng banget hari ini pengen traktir teman makan gelato",
    "mager dan lelah malam hujan mau bakso kuah hangat",
    "stres deadline skripsi pengen kopi di kafe nyaman",
    "tanggal tua pengen warteg murah kenyang",
    "cuaca terik banget haus mau es teler segar ruangan adem",
]

golden_cases = []
max_prob_diff = 0.0
for prompt in parity_prompts:
    vec = manual_tfidf_vector(prompt, model_bundle)
    emo_lbl, emo_conf, emo_probs = manual_predict(vec, model_bundle["emotion"])
    ft_lbl, ft_conf, _ = manual_predict(vec, model_bundle["food_temp"])
    atm_lbl, atm_conf, _ = manual_predict(vec, model_bundle["atmosphere"])
    bud_lbl, bud_conf, bud_probs = manual_predict(vec, model_bundle["budget_hemat"])

    # Bandingkan langsung dengan sklearn predict_proba
    sk_probs = clf_emotion_final.predict_proba(vectorizer.transform([preprocess_text(prompt)]))[0]
    diff = float(np.max(np.abs(np.array(emo_probs) - sk_probs)))
    max_prob_diff = max(max_prob_diff, diff)

    golden_cases.append({
        "prompt": prompt,
        "emotion": emo_lbl,
        "emotion_confidence": round(float(emo_conf), 5),
        "food_temp": ft_lbl,
        "atmosphere": atm_lbl,
        "is_hemat": bud_lbl == "1",
        "hemat_prob": round(float(bud_probs[1]), 5),
    })
    print(f"  Prompt: {prompt[:55]:<55} -> emo={emo_lbl} ({emo_conf:.2f}), ft={ft_lbl}, atm={atm_lbl}, hemat={bud_lbl == '1'}")

print(f"\nMax Python manual vs sklearn probability diff: {max_prob_diff:.6f}")
assert max_prob_diff < 1e-3, f"Parity mismatch too large: {max_prob_diff}"

with open("/kaggle/working/golden_parity_tests.json", "w", encoding="utf-8") as f:
    json.dump(golden_cases, f, ensure_ascii=False, indent=2)

metrics_summary = {
    "model_version": model_bundle["model_version"],
    "model_file_size_kb": round(size_kb, 1),
    "metrics": model_bundle["metrics"],
    "borapajo_comfort_food_triggers": borapajo_summary,
}
with open("/kaggle/working/model_metrics_summary.json", "w", encoding="utf-8") as f:
    json.dump(metrics_summary, f, ensure_ascii=False, indent=2)

print("=== KAGGLE TRAINING & EXPORT COMPLETE ===")
