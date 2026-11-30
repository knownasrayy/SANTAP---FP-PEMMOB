package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.Place;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verifikasi mandiri Tahap 1 (M1 - 30 Nov 2026) dalam Java 11 murni tanpa library eksternal.
 * Menguji validitas 36 POI seed, 5 Emoji Mood, prompt curhat mahasiswa, rumus skor 40/25/15/20,
 * warna pin, ReasonBuilder, weightedShuffleTopN, filter, dan target latensi < 300 ms.
 */
public class OfflineCoreVerificationTest {

    private static final String SEED_PATH = "app/src/main/assets/seed_places_surabaya.json";
    private static final double ITS_LAT = -7.2855;
    private static final double ITS_LON = 112.7948;
    private static final double SURABAYA_DEFAULT_LAT = -7.2575;
    private static final double SURABAYA_DEFAULT_LON = 112.7521;

    public static void main(String[] args) throws Exception {
        List<Place> places = loadSeedPlaces(SEED_PATH);
        validateSeedIntegrity(places);
        System.out.println("[PASS] Seed validation: " + places.size() + " POI kuliner Surabaya valid.");

        OfflineMoodLexicon lexicon = new OfflineMoodLexicon();
        ContextFusionScorer scorer = new ContextFusionScorer();

        testRainyTiredSoupPrompt(places, lexicon, scorer);
        testHotSunnyColdAcPrompt(places, lexicon, scorer);
        testStressStudyCafePrompt(places, lexicon, scorer);
        testFiveQuickEmojisAndSurabayaDefault(places, lexicon, scorer);
        testShakeShuffleAndFilter(places, lexicon, scorer);
        testLatencyUnder300Ms(places, lexicon, scorer);

        System.out.println("\n=== SEMUA VERIFIKASI TAHAP 1 (OFFLINE CORE & SEED) LULUS 100% ===");
    }

    private static void validateSeedIntegrity(List<Place> places) {
        assertTrue(places.size() >= 30 && places.size() <= 50,
                "Jumlah POI harus 30-50 sesuai SSOT F-10, ditemukan: " + places.size());

        Set<String> validCategories = new HashSet<>(Arrays.asList(
                "warung", "kafe", "resto", "kedai_minum", "bakmi_kuah"));
        Set<String> validFoodTemp = new HashSet<>(Arrays.asList(
                "hot_soup", "warm", "cold_fresh", "neutral"));
        Set<String> validLightPref = new HashSet<>(Arrays.asList(
                "dim_cozy", "bright_ac", "any"));
        Set<Integer> ids = new HashSet<>();

        for (Place p : places) {
            assertTrue(ids.add(p.id), "Duplicate place id: " + p.id);
            assertTrue(p.name != null && !p.name.isEmpty(), "Nama kosong untuk id " + p.id);
            assertTrue(validCategories.contains(p.category), "Kategori tidak valid: " + p.category);
            assertTrue(validFoodTemp.contains(p.foodTemp), "food_temp tidak valid: " + p.foodTemp);
            assertTrue(validLightPref.contains(p.lightPref), "light_pref tidak valid: " + p.lightPref);
            assertTrue(p.priceTier >= 1 && p.priceTier <= 3, "price_tier tidak valid: " + p.priceTier);
            assertTrue(p.latitude < -7.0 && p.latitude > -7.5, "Latitude di luar Surabaya: " + p.latitude);
            assertTrue(p.longitude > 112.5 && p.longitude < 113.0, "Longitude di luar Surabaya: " + p.longitude);
            assertTrue(p.moodTags != null && !p.moodTags.isEmpty(), "mood_tags kosong untuk id " + p.id);
            assertTrue(p.weatherTags != null && !p.weatherTags.isEmpty(), "weather_tags kosong untuk id " + p.id);
        }
    }

    private static void testRainyTiredSoupPrompt(
            List<Place> places,
            OfflineMoodLexicon lexicon,
            ContextFusionScorer scorer
    ) {
        MoodAnalysisInput input = new MoodAnalysisInput();
        input.rawText = "lagi capek banget butuh yang berkuah hangat dan murah";
        input.userLat = ITS_LAT;
        input.userLon = ITS_LON;
        input.weatherTempC = 24.0f;
        input.isRaining = true;
        input.isDay = false;
        input.ambientLux = 8.0f;

        ParsedMoodIntent intent = lexicon.analyze(input);
        assertEquals("lelah", intent.detectedEmotion, "Emotion harus lelah");
        assertEquals("hot_soup", intent.preferredFoodTemp, "Food temp harus hot_soup");
        assertEquals(1, intent.maxPriceTier, "Max price tier harus 1 (hemat)");
        assertEquals(ParsedMoodIntent.SOURCE_OFFLINE_FALLBACK, intent.analysisSource, "Source offline");

        List<ScoredPlace> scored = scorer.scoreAll(places, input, intent);
        ScoredPlace top = scored.get(0);
        assertEquals("hot_soup", top.place.foodTemp, "Top #1 harus berkuah hangat");
        assertTrue(top.place.isIndoor, "Top #1 saat hujan harus indoor");
        assertEquals(1, top.place.priceTier, "Top #1 harus hemat");
        assertEquals(ScoredPlace.PinColor.GREEN, top.pinColor, "Top #1 harus PinColor GREEN (>=75)");
        assertTrue(top.aiReason.toLowerCase(Locale.ROOT).contains("hujan"), "Alasan harus menyebut cuaca hujan");
        assertTrue(top.aiReason.toLowerCase(Locale.ROOT).contains("malam"), "Alasan harus menyebut malam");

        System.out.println("[PASS] Test 1 (Capek + Kuah Murah + Hujan Malam): Top #1 = "
                + top.place.name + " (Skor " + top.totalScore + ", " + top.pinColor + ")");
        System.out.println("       Alasan: " + top.aiReason);
    }

    private static void testHotSunnyColdAcPrompt(
            List<Place> places,
            OfflineMoodLexicon lexicon,
            ContextFusionScorer scorer
    ) {
        MoodAnalysisInput input = new MoodAnalysisInput();
        input.rawText = "panas banget gerah pengen yang seger dan ber-AC";
        input.userLat = ITS_LAT;
        input.userLon = ITS_LON;
        input.weatherTempC = 34.0f;
        input.isRaining = false;
        input.isDay = true;
        input.ambientLux = 1600.0f;

        ParsedMoodIntent intent = lexicon.analyze(input);
        assertEquals("cold_fresh", intent.preferredFoodTemp, "Food temp harus cold_fresh");
        assertEquals("indoor_ac", intent.preferredAtmosphere, "Atmosphere harus indoor_ac");

        List<ScoredPlace> scored = scorer.scoreAll(places, input, intent);
        ScoredPlace top = scored.get(0);
        assertEquals("cold_fresh", top.place.foodTemp, "Top #1 saat panas terik harus cold_fresh");
        assertTrue(top.place.hasAc, "Top #1 saat panas terik harus ber-AC");
        assertTrue(top.aiReason.toLowerCase(Locale.ROOT).contains("siang terik"), "Alasan harus menyebut siang terik");

        System.out.println("[PASS] Test 2 (Panas Terik + Seger Ber-AC): Top #1 = "
                + top.place.name + " (Skor " + top.totalScore + ", " + top.pinColor + ")");
        System.out.println("       Alasan: " + top.aiReason);
    }

    private static void testStressStudyCafePrompt(
            List<Place> places,
            OfflineMoodLexicon lexicon,
            ContextFusionScorer scorer
    ) {
        MoodAnalysisInput input = new MoodAnalysisInput();
        input.rawText = "pusing tugas pengen tempat nugas yang tenang";
        input.userLat = ITS_LAT;
        input.userLon = ITS_LON;
        input.weatherTempC = 27.0f;
        input.isRaining = false;
        input.isDay = false;
        input.ambientLux = 25.0f;

        ParsedMoodIntent intent = lexicon.analyze(input);
        assertEquals("stres", intent.detectedEmotion, "Emotion harus stres");
        assertTrue(intent.extraKeywords.contains("nugas"), "Keyword nugas harus terdeteksi");

        List<ScoredPlace> scored = scorer.scoreAll(places, input, intent);
        ScoredPlace top = scored.get(0);
        assertTrue(top.place.moodTags.contains("nugas"), "Top #1 harus cocok untuk nugas");
        assertTrue(top.totalScore >= 75.0f, "Top #1 skor harus >= 75");

        System.out.println("[PASS] Test 3 (Pusing Tugas + Nugas Malam): Top #1 = "
                + top.place.name + " (Skor " + top.totalScore + ", " + top.pinColor + ")");
    }

    private static void testFiveQuickEmojisAndSurabayaDefault(
            List<Place> places,
            OfflineMoodLexicon lexicon,
            ContextFusionScorer scorer
    ) {
        String[] emojis = {"stres", "lelah", "senang", "hemat", "lapar"};
        for (String emoji : emojis) {
            MoodAnalysisInput input = new MoodAnalysisInput();
            input.selectedEmoji = emoji;
            input.userLat = SURABAYA_DEFAULT_LAT;
            input.userLon = SURABAYA_DEFAULT_LON;
            input.weatherTempC = 29.0f;
            input.isDay = true;
            input.ambientLux = 400.0f;

            ParsedMoodIntent intent = lexicon.analyze(input);
            assertEquals(emoji, intent.detectedEmotion, "Emoji mapping gagal untuk: " + emoji);

            List<ScoredPlace> scored = scorer.scoreAll(places, input, intent);
            assertEquals(places.size(), scored.size(), "Jumlah hasil harus sama dengan jumlah POI");
            assertTrue(scored.get(0).totalScore >= scored.get(scored.size() - 1).totalScore,
                    "Hasil harus terurut menurun");
            if ("hemat".equals(emoji)) {
                assertEquals(1, scored.get(0).place.priceTier, "Emoji hemat harus memprioritaskan price_tier 1");
            }
        }
        System.out.println("[PASS] Test 4 (5 Emoji Cepat + Koordinat Default Surabaya -7.2575, 112.7521): Valid.");
    }

    private static void testShakeShuffleAndFilter(
            List<Place> places,
            OfflineMoodLexicon lexicon,
            ContextFusionScorer scorer
    ) {
        MoodAnalysisInput input = new MoodAnalysisInput();
        input.selectedEmoji = "lapar";
        input.userLat = ITS_LAT;
        input.userLon = ITS_LON;
        input.weatherTempC = 28.0f;
        input.isDay = true;
        input.ambientLux = 500.0f;

        ParsedMoodIntent intent = lexicon.analyze(input);
        List<ScoredPlace> scored = scorer.scoreAll(places, input, intent);
        List<ScoredPlace> shuffled = scorer.weightedShuffleTopN(scored, 6, new Random(42L));

        assertEquals(scored.size(), shuffled.size(), "Shake shuffle tidak boleh mengubah jumlah item");
        Set<Integer> originalTop6Ids = new HashSet<>();
        for (int i = 0; i < 6; i++) {
            originalTop6Ids.add(scored.get(i).place.id);
        }
        assertTrue(originalTop6Ids.contains(shuffled.get(0).place.id),
                "Hasil shake #1 harus tetap berasal dari kandidat Top 6 relevan");

        List<ScoredPlace> filtered = scorer.applyFilter(scored, 1500.0f, 1);
        for (ScoredPlace item : filtered) {
            assertTrue(item.distanceMeters <= 1500.0f, "Filter radius bocor");
            assertTrue(item.place.priceTier <= 1, "Filter harga bocor");
        }
        System.out.println("[PASS] Test 5 (Shake Weighted Shuffle Top-6 & Filter Radius/Harga): Valid ("
                + filtered.size() + " tempat hemat <= 1.5 km sekitar ITS).");
    }

    private static void testLatencyUnder300Ms(
            List<Place> places,
            OfflineMoodLexicon lexicon,
            ContextFusionScorer scorer
    ) {
        MoodAnalysisInput input = new MoodAnalysisInput();
        input.rawText = "capek kuliah hujan butuh mie kuah hangat hemat";
        input.userLat = ITS_LAT;
        input.userLon = ITS_LON;
        input.weatherTempC = 24.5f;
        input.isRaining = true;
        input.isDay = false;
        input.ambientLux = 12.0f;

        long startNs = System.nanoTime();
        ParsedMoodIntent intent = lexicon.analyze(input);
        List<ScoredPlace> scored = scorer.scoreAll(places, input, intent);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        assertTrue(!scored.isEmpty(), "Hasil scoring tidak boleh kosong");
        assertTrue(elapsedMs < 300L, "Latensi offline melebihi target SSOT F-11 (<300 ms): " + elapsedMs + " ms");
        System.out.println("[PASS] Test 6 (Latensi Offline Engine): " + elapsedMs + " ms (target SSOT F-11 < 300 ms).");
    }

    private static List<Place> loadSeedPlaces(String filePath) throws IOException {
        String json = new String(Files.readAllBytes(Paths.get(filePath)), StandardCharsets.UTF_8);
        List<Place> places = new ArrayList<>();
        Matcher objMatcher = Pattern.compile("\\{([^{}]+)\\}").matcher(json);
        while (objMatcher.find()) {
            String block = objMatcher.group(1);
            Place p = new Place();
            p.id = extractInt(block, "id");
            p.name = extractString(block, "name");
            p.category = extractString(block, "category");
            p.latitude = extractDouble(block, "latitude");
            p.longitude = extractDouble(block, "longitude");
            p.address = extractString(block, "address");
            p.priceTier = extractInt(block, "price_tier");
            p.isIndoor = extractBoolean(block, "is_indoor");
            p.hasAc = extractBoolean(block, "has_ac");
            p.foodTemp = extractString(block, "food_temp");
            p.moodTags = extractString(block, "mood_tags");
            p.weatherTags = extractString(block, "weather_tags");
            p.lightPref = extractString(block, "light_pref");
            p.userVibeTags = extractString(block, "user_vibe_tags");
            p.baseRating = (float) extractDouble(block, "base_rating");
            places.add(p);
        }
        return places;
    }

    private static String extractString(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(block);
        if (!m.find()) {
            throw new IllegalStateException("Field string tidak ditemukan: " + key);
        }
        return m.group(1);
    }

    private static int extractInt(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(block);
        if (!m.find()) {
            throw new IllegalStateException("Field int tidak ditemukan: " + key);
        }
        return Integer.parseInt(m.group(1));
    }

    private static double extractDouble(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(block);
        if (!m.find()) {
            throw new IllegalStateException("Field double tidak ditemukan: " + key);
        }
        return Double.parseDouble(m.group(1));
    }

    private static boolean extractBoolean(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)").matcher(block);
        if (!m.find()) {
            throw new IllegalStateException("Field boolean tidak ditemukan: " + key);
        }
        return Boolean.parseBoolean(m.group(1));
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("ASSERTION FAILED: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("ASSERTION FAILED: " + message
                    + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }
}
