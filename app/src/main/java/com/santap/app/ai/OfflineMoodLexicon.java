package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Mesin analisis mood offline berbasis kamus kata kunci Bahasa Indonesia
 * (acuan IndoNLU EmoT & Kaggle Food choices) serta pemetaan 5 Emoji Mood Cepat.
 * Berjalan deterministik di perangkat (< 300 ms) sebagai jalur cepat emoji maupun fallback offline (ADR-002).
 */
public class OfflineMoodLexicon {

    private static final Map<String, List<String>> EMOTION_KEYWORDS = new LinkedHashMap<>();

    static {
        EMOTION_KEYWORDS.put("stres", Arrays.asList(
                "stres", "stress", "pusing", "pening", "tugas", "deadline", "skripsi", "ujian",
                "galau", "sedih", "bete", "badmood", "bad mood", "jenuh", "burnout", "mumet", "kesel", "marah"
        ));
        EMOTION_KEYWORDS.put("lelah", Arrays.asList(
                "lelah", "capek", "cape", "letih", "lesu", "mager", "ngantuk", "pegel",
                "habis kelas", "abis kelas", "praktikum", "pulang kerja", "butuh istirahat", "lemas"
        ));
        EMOTION_KEYWORDS.put("hemat", Arrays.asList(
                "hemat", "murah", "bokek", "akhir bulan", "irit", "budget", "kantung tipis",
                "dompet tipis", "terjangkau", "ekonomis", "murmer", "tanggal tua"
        ));
        EMOTION_KEYWORDS.put("lapar", Arrays.asList(
                "lapar", "laper", "kelaparan", "keroncongan", "kenyang", "makan berat",
                "porsi besar", "porsi banyak", "nasi", "belum makan"
        ));
        EMOTION_KEYWORDS.put("senang", Arrays.asList(
                "senang", "seneng", "bahagia", "happy", "hepi", "seru", "rayain", "traktir",
                "nongkrong", "kumpul", "hangout", "rame", "semangat", "gembira"
        ));
        EMOTION_KEYWORDS.put("santai", Arrays.asList(
                "santai", "nyantai", "chill", "gabut", "bosan", "bosen", "tenang", "nugas",
                "nongki", "ngopi", "wfc", "belajar", "sore"
        ));
    }

    private static final List<String> NEGATION_MARKERS = Arrays.asList(
            "jangan", "gak", "ga", "nggak", "ngga", "tidak", "tdk", "gk", "bukan", "batal", "selain", "tanpa", "anti"
    );

    private static final List<String> NEGATED_EXPENSIVE_PHRASES = Arrays.asList(
            "jangan mahal", "jangan terlalu mahal", "jangan yang terlalu mahal", "jangan yang mahal",
            "tidak mahal", "tidak terlalu mahal", "gak mahal", "ga mahal", "nggak mahal", "ngga mahal",
            "tidak kemahalan", "kemahalan", "di bawah 20", "dibawah 20", "di bawah 25", "dibawah 25",
            "ramah kantong", "pas-pasan", "pas pasan", "dompet sekarat", "kantung sekarat", "budget tipis",
            "duit pas-pasan", "duit pas pasan", "cekak"
    );

    private static final List<String> HOT_SOUP_KEYWORDS = Arrays.asList(
            "kuah", "berkuah", "kuah hangat", "bakso", "soto", "rawon", "ramen", "mie ayam", "bakmi",
            "sop", "sup", "bubur", "anget", "kedinginan", "cuaca dingin"
    );

    private static final List<String> WARM_FOOD_KEYWORDS = Arrays.asList(
            "nasi goreng", "penyetan", "geprek", "bebek", "padang", "sate", "warteg",
            "nasi", "ayam", "hangat", "makanan hangat", "comfort food", "makan berat",
            "pedas", "pedes", "sambel", "sambal", "sego sambel"
    );

    private static final List<String> COLD_FRESH_KEYWORDS = Arrays.asList(
            "seger", "segar", "dingin", "minuman dingin", "kopi dingin", "es", "ice", "gelato", "jus", "boba", "teh",
            "gerah", "haus", "kopi susu", "cold brew", "manis dingin", "ice cream", "es krim", "es teler", "es buah", "dessert dingin"
    );

    private static final List<String> INDOOR_AC_KEYWORDS = Arrays.asList(
            "ac", "ber-ac", "adem", "gerah", "panas", "terik", "mall", "nyaman", "sejuk"
    );

    private static final List<String> INDOOR_COZY_KEYWORDS = Arrays.asList(
            "cozy", "tenang", "nugas", "belajar", "wifi", "kafe", "cafe", "ngopi",
            "redup", "indoor", "berteduh", "hujan", "nyantai", "santai"
    );

    /**
     * Menganalisis MoodAnalysisInput secara lokal tanpa internet.
     */
    public ParsedMoodIntent analyze(MoodAnalysisInput input) {
        if (input == null) {
            return new ParsedMoodIntent();
        }

        String emojiKey = normalizeEmoji(input.selectedEmoji);
        String text = input.rawText != null ? input.rawText.toLowerCase(Locale.ROOT).trim() : "";
        String initialPref = input.initialFoodPref != null ? input.initialFoodPref.toLowerCase(Locale.ROOT).trim() : "";

        // 1. Tentukan baseline dari emoji jika dipilih
        String emotion = emojiKey != null ? emojiKey : "santai";
        String foodTemp = "neutral";
        String atmosphere = "any";
        int maxPriceTier = 3;
        Set<String> keywords = new LinkedHashSet<>();

        if (emojiKey != null) {
            switch (emojiKey) {
                case "stres":
                    foodTemp = "warm";
                    atmosphere = "indoor_cozy";
                    maxPriceTier = 3;
                    keywords.add("stres");
                    break;
                case "lelah":
                    foodTemp = "hot_soup";
                    atmosphere = "indoor_cozy";
                    maxPriceTier = 2;
                    keywords.add("lelah");
                    break;
                case "senang":
                    foodTemp = "neutral";
                    atmosphere = "any";
                    maxPriceTier = 3;
                    keywords.add("senang");
                    break;
                case "hemat":
                    foodTemp = "neutral";
                    atmosphere = "any";
                    maxPriceTier = 1;
                    keywords.add("hemat");
                    break;
                case "lapar":
                    foodTemp = "warm";
                    atmosphere = "any";
                    maxPriceTier = 2;
                    keywords.add("lapar");
                    break;
                default:
                    emotion = "santai";
                    keywords.add("santai");
                    break;
            }
        }

        // 2. Perkaya atau override berdasarkan prompt teks bebas Bahasa Indonesia
        if (!text.isEmpty()) {
            String detectedFromText = detectDominantEmotion(text);
            if (detectedFromText != null) {
                emotion = detectedFromText;
                keywords.add(detectedFromText);
            }

            // Deteksi keinginan harga hemat dari teks (termasuk negasi "jangan terlalu mahal", "kemahalan", dll.)
            if (containsAnyPositive(text, EMOTION_KEYWORDS.get("hemat"))
                    || containsAny(text, NEGATED_EXPENSIVE_PHRASES)) {
                maxPriceTier = 1;
                keywords.add("hemat");
            }

            // Deteksi suhu / tipe hidangan dari teks dengan pengabaian klausa negasi ("jangan bakso", "selain kopi", dll.)
            boolean wantsHotSoup = containsAnyPositive(text, HOT_SOUP_KEYWORDS);
            boolean wantsColdFresh = containsAnyPositive(text, COLD_FRESH_KEYWORDS);
            boolean wantsWarmFood = containsAnyPositive(text, WARM_FOOD_KEYWORDS);

            if (wantsHotSoup && !wantsColdFresh) {
                foodTemp = "hot_soup";
                keywords.add("kuah");
            } else if (wantsColdFresh && !wantsHotSoup) {
                foodTemp = "cold_fresh";
                keywords.add("segar");
            } else if (wantsHotSoup && wantsColdFresh) {
                // Jika keduanya muncul positif (misal "kuah anget ben balik seger"), utamakan eksplisit kuah/bakso/soto
                if (containsAnyPositive(text, Arrays.asList("kuah", "berkuah", "bakso", "soto", "rawon", "ramen", "mie ayam", "sop", "sup"))) {
                    foodTemp = "hot_soup";
                    keywords.add("kuah");
                } else {
                    foodTemp = "cold_fresh";
                    keywords.add("segar");
                }
            } else if (wantsWarmFood) {
                foodTemp = "warm";
                keywords.add("hangat");
            }

            // Deteksi suasana tempat dari teks
            if (containsAnyPositive(text, INDOOR_AC_KEYWORDS)) {
                atmosphere = "indoor_ac";
                keywords.add("ac");
            } else if (containsAnyPositive(text, INDOOR_COZY_KEYWORDS)) {
                atmosphere = "indoor_cozy";
            }

            // Ekstrak kata kunci spesifik tambahan (termasuk tubes/deadline/wifi/cafe -> BUG-SANTAP-020)
            if (containsAnyPositive(text, Arrays.asList("nugas", "tugas", "tubes", "deadline", "skripsi", "belajar", "wifi", "wfc"))) {
                keywords.add("nugas");
                if ("any".equals(atmosphere)) {
                    atmosphere = "indoor_cozy";
                }
            }
            if (containsAnyPositive(text, Arrays.asList("pedas", "pedes", "sambel", "sambal", "geprek", "penyet", "penyetan"))) {
                keywords.add("pedas");
            }
            if (containsAnyPositive(text, Arrays.asList("kopi", "ngopi", "kafe", "cafe", "wifi", "wfc"))) {
                keywords.add("kopi");
                keywords.add("kafe");
            }
            if (containsAnyPositive(text, Arrays.asList("traktir", "rame", "rame-rame", "kumpul", "nongkrong", "sidang"))) {
                keywords.add("nongkrong");
            }
            if (containsAnyPositive(text, Arrays.asList("manis", "es krim", "gelato"))) {
                keywords.add("manis");
            }
        }

        // 3. Gunakan preferensi makanan awal akun jika preferensi hidangan masih netral
        if (!initialPref.isEmpty()) {
            if ("neutral".equals(foodTemp)) {
                if (containsAny(initialPref, HOT_SOUP_KEYWORDS)) {
                    foodTemp = "hot_soup";
                } else if (containsAny(initialPref, COLD_FRESH_KEYWORDS)) {
                    foodTemp = "cold_fresh";
                } else if (containsAny(initialPref, WARM_FOOD_KEYWORDS)) {
                    foodTemp = "warm";
                }
            }
            if (containsAny(initialPref, EMOTION_KEYWORDS.get("hemat")) && maxPriceTier > 1) {
                maxPriceTier = Math.min(maxPriceTier, 2);
            }
            for (String token : initialPref.split("[,;\\s]+")) {
                String cleaned = token.trim();
                if (!cleaned.isEmpty()) {
                    keywords.add(cleaned);
                }
            }
        }

        // 4. Penyesuaian konteks atmosfer jika suhu hidangan masih netral
        if ("neutral".equals(foodTemp)) {
            if (input.isRaining || input.weatherTempC < 25.0f) {
                foodTemp = "hot_soup";
            } else if (input.weatherTempC > 31.0f || input.isBrightHotOutdoor()) {
                foodTemp = "cold_fresh";
            }
        }
        if ("any".equals(atmosphere)) {
            if (input.isRaining || input.isDarkOrDimAtmosphere()) {
                atmosphere = "indoor_cozy";
            } else if (input.weatherTempC > 31.0f || input.isBrightHotOutdoor()) {
                atmosphere = "indoor_ac";
            }
        }

        // 5. Hormati filter harga UI bila dipilih pengguna
        if (input.filterMaxPriceTier >= 1 && input.filterMaxPriceTier <= 3) {
            maxPriceTier = Math.min(maxPriceTier, input.filterMaxPriceTier);
        }

        String reasonHint = buildReasonHint(emotion, foodTemp, atmosphere, maxPriceTier, text);

        return new ParsedMoodIntent(
                emotion,
                foodTemp,
                atmosphere,
                maxPriceTier,
                ParsedMoodIntent.SOURCE_OFFLINE_FALLBACK,
                reasonHint,
                new ArrayList<>(keywords)
        );
    }

    private String normalizeEmoji(String selectedEmoji) {
        if (selectedEmoji == null || selectedEmoji.trim().isEmpty()) {
            return null;
        }
        String lower = selectedEmoji.toLowerCase(Locale.ROOT).trim();
        if (lower.contains("stres") || lower.contains("stress")) {
            return "stres";
        }
        if (lower.contains("lelah") || lower.contains("capek")) {
            return "lelah";
        }
        if (lower.contains("senang") || lower.contains("happy")) {
            return "senang";
        }
        if (lower.contains("hemat") || lower.contains("murah")) {
            return "hemat";
        }
        if (lower.contains("lapar") || lower.contains("laper")) {
            return "lapar";
        }
        if (lower.contains("santai") || lower.contains("nugas")) {
            return "santai";
        }
        return null;
    }

    private String detectDominantEmotion(String text) {
        String bestEmotion = null;
        int bestHits = 0;

        for (Map.Entry<String, List<String>> entry : EMOTION_KEYWORDS.entrySet()) {
            int hits = 0;
            for (String keyword : entry.getValue()) {
                if (containsWordOrPhrase(text, keyword)) {
                    hits++;
                }
            }
            if (hits > bestHits) {
                bestHits = hits;
                bestEmotion = entry.getKey();
            }
        }
        return bestEmotion;
    }

    private boolean containsAny(String text, List<String> keywords) {
        if (text == null || keywords == null) {
            return false;
        }
        for (String keyword : keywords) {
            if (containsWordOrPhrase(text, keyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsAnyPositive(String text, List<String> keywords) {
        if (text == null || keywords == null) {
            return false;
        }
        for (String keyword : keywords) {
            if (containsPositiveWordOrPhrase(text, keyword)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pencocokan batas kata yang mengabaikan kemunculan yang didahului negasi Bahasa Indonesia
     * dalam jendela <= 3 kata sebelum kata kunci (misal "jangan bakso", "batal ngopi", "gak makan pedas").
     */
    private boolean containsPositiveWordOrPhrase(String text, String keyword) {
        if (text == null || keyword == null || keyword.isEmpty()) {
            return false;
        }
        String regex = "(?<![\\p{L}\\p{Nd}])" + Pattern.quote(keyword) + "(?![\\p{L}\\p{Nd}])";
        java.util.regex.Matcher matcher = Pattern.compile(regex).matcher(text);
        while (matcher.find()) {
            if (!isPrecededByNegation(text, matcher.start())) {
                return true;
            }
        }
        return false;
    }

    private boolean isPrecededByNegation(String text, int matchStart) {
        if (matchStart <= 0) {
            return false;
        }
        int lookbackStart = Math.max(0, matchStart - 36);
        String prefix = text.substring(lookbackStart, matchStart);
        // Jangan menyeberangi batas klausa (, . ! ? ; atau kata penghubung kontras "tapi"/"tetapi"/"malah")
        int lastBreak = Math.max(
                Math.max(prefix.lastIndexOf(','), prefix.lastIndexOf('.')),
                Math.max(prefix.lastIndexOf(';'), Math.max(prefix.lastIndexOf('!'), prefix.lastIndexOf('?')))
        );
        if (lastBreak >= 0) {
            prefix = prefix.substring(lastBreak + 1);
        }
        String[] rawTokens = prefix.trim().split("\\s+");
        int checked = 0;
        for (int i = rawTokens.length - 1; i >= 0 && checked < 3; i--) {
            String tok = rawTokens[i].replaceAll("[^\\p{L}\\p{Nd}-]", "").toLowerCase(Locale.ROOT);
            if (tok.isEmpty()) {
                continue;
            }
            if ("tapi".equals(tok) || "tetapi".equals(tok) || "malah".equals(tok) || "butuh".equals(tok)
                    || "pengen".equals(tok) || "mau".equals(tok) || "cari".equals(tok)) {
                break;
            }
            if (NEGATION_MARKERS.contains(tok)) {
                return true;
            }
            checked++;
        }
        return false;
    }

    /**
     * Pencocokan batas kata agar tidak terjadi false-positive substring
     * (misal "banget" tidak boleh cocok dengan "anget", "stres" tidak boleh cocok dengan "es").
     */
    private boolean containsWordOrPhrase(String text, String keyword) {
        if (text == null || keyword == null || keyword.isEmpty()) {
            return false;
        }
        String regex = "(?<![\\p{L}\\p{Nd}])" + Pattern.quote(keyword) + "(?![\\p{L}\\p{Nd}])";
        return Pattern.compile(regex).matcher(text).find();
    }

    private String buildReasonHint(
            String emotion,
            String foodTemp,
            String atmosphere,
            int maxPriceTier,
            String rawText
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("mood ").append(emotion);
        if ("hot_soup".equals(foodTemp)) {
            sb.append(", butuh sajian berkuah hangat");
        } else if ("cold_fresh".equals(foodTemp)) {
            sb.append(", butuh yang segar/dingin");
        } else if ("warm".equals(foodTemp)) {
            sb.append(", butuh makanan hangat mengenyangkan");
        }
        if (maxPriceTier == 1) {
            sb.append(", budget hemat");
        }
        if ("indoor_ac".equals(atmosphere)) {
            sb.append(", tempat ber-AC");
        } else if ("indoor_cozy".equals(atmosphere)) {
            sb.append(", suasana indoor nyaman");
        }
        if (rawText != null && !rawText.isEmpty() && rawText.contains("nugas")) {
            sb.append(", cocok buat nugas");
        }
        return sb.toString();
    }
}
