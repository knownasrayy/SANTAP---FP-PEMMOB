package com.santap.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.Place;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.ui.common.MoodVisualPalette;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GalauMoodRegressionTest {

    private static LocalTrainedMoodModel mlModel;
    private static List<Place> seedPlaces;
    private static HybridMoodAnalyzer offlineAnalyzer;
    private static ContextFusionScorer scorer;

    @BeforeClass
    public static void setUpAll() throws Exception {
        File modelFile = resolveAssetFile("app/src/main/assets/santap_trained_model.json");
        File seedFile = resolveAssetFile("app/src/main/assets/seed_places_surabaya.json");
        try (FileInputStream fis = new FileInputStream(modelFile)) {
            mlModel = LocalTrainedMoodModel.loadFromStream(fis);
        }
        seedPlaces = loadSeedPlaces(seedFile);
        offlineAnalyzer = new HybridMoodAnalyzer(new LlmApiService(""), new OfflineMoodLexicon(), mlModel);
        scorer = new ContextFusionScorer();
    }

    @Test
    public void galauPrompt_detectsStresLocallyAndMapsToCalmVisualTheme() {
        MoodAnalysisInput input = makeInput("Lelah", "moodnya lagi galau", 27f, false, 35f, false);
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);

        assertEquals(ParsedMoodIntent.SOURCE_LOCAL_ML, intent.analysisSource);
        assertEquals("stres", intent.detectedEmotion);
        assertTrue(intent.confidence >= mlModel.getConfidenceThreshold());
        assertEquals(MoodVisualPalette.ThemeMode.CALM, MoodVisualPalette.resolveThemeMode(intent.detectedEmotion));

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        assertFalse(ranked.isEmpty());
        assertTrue(ranked.get(0).totalScore >= 75f);
    }

    @Test
    public void galauWithExplicitSweetCold_preservesColdFreshPreference() {
        MoodAnalysisInput input = makeInput(
                "Lelah",
                "galau baru putus pacar pengen makan manis dingin",
                28f,
                false,
                40f,
                false
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        assertEquals("cold_fresh", intent.preferredFoodTemp);

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        assertEquals("cold_fresh", ranked.get(0).place.foodTemp);
    }

    @Test
    public void galauBudgetWarmInHotWeather_doesNotReturnIceCreamFirst() {
        MoodAnalysisInput input = makeInput(
                "Hemat",
                "lagi galau akhir bulan dompet tipis butuh makanan hangat murah",
                34f,
                false,
                1100f,
                true
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        assertEquals(1, intent.maxPriceTier);

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        Place top = ranked.get(0).place;
        assertEquals(1, top.priceTier);
        assertNotEquals("cold_fresh", top.foodTemp);
    }

    @Test
    public void galauExplicitHotSoupInHotWeather_stillPrioritizesHotSoup() {
        MoodAnalysisInput input = makeInput(
                "Lelah",
                "sedih galau hujan deras butuh kuah hangat biar tenang",
                34f,
                false,
                1100f,
                true
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        assertEquals("hot_soup", intent.preferredFoodTemp);

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        assertEquals("hot_soup", ranked.get(0).place.foodTemp);
    }

    @Test
    public void galauWithSlangPedes_extractsSpicyKeywordAndBoostsSpicyFood() {
        MoodAnalysisInput input = makeInput(
                "Lelah",
                "patah hati galau berat pengen comfort food pedes",
                27f,
                false,
                35f,
                false
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        assertTrue(intent.extraKeywords.contains("pedas"));

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        String topName = ranked.get(0).place.name.toLowerCase(Locale.ROOT);
        assertTrue(
                "Expected spicy comfort food at Top #1, got: " + ranked.get(0).place.name,
                topName.contains("penyet") || topName.contains("sambel") || topName.contains("sambal")
                        || topName.contains("geprek") || topName.contains("rawon") || topName.contains("gacoan")
        );
    }

    private static MoodAnalysisInput makeInput(
            String emoji,
            String text,
            float tempC,
            boolean rain,
            float lux,
            boolean isDay
    ) {
        MoodAnalysisInput in = new MoodAnalysisInput();
        in.selectedEmoji = emoji;
        in.rawText = text;
        in.userLat = -7.2820;
        in.userLon = 112.7944;
        in.weatherTempC = tempC;
        in.isRaining = rain;
        in.ambientLux = lux;
        in.isDay = isDay;
        return in;
    }

    private static File resolveAssetFile(String repoRelativePath) {
        File direct = new File(repoRelativePath);
        if (direct.exists()) {
            return direct;
        }
        String stripApp = repoRelativePath.startsWith("app/")
                ? repoRelativePath.substring(4)
                : repoRelativePath;
        return new File(stripApp);
    }

    private static List<Place> loadSeedPlaces(File seedFile) throws Exception {
        String raw = new String(Files.readAllBytes(seedFile.toPath()), StandardCharsets.UTF_8);
        List<Place> list = new ArrayList<>();
        Matcher objMatcher = Pattern.compile("\\{[^}]+\\}").matcher(raw);
        while (objMatcher.find()) {
            String obj = objMatcher.group();
            list.add(new Place(
                    parseInt(obj, "id", 0),
                    parseStr(obj, "name", ""),
                    parseStr(obj, "category", "warung"),
                    parseDbl(obj, "latitude", -7.2820),
                    parseDbl(obj, "longitude", 112.7944),
                    parseStr(obj, "address", ""),
                    parseInt(obj, "price_tier", 1),
                    parseBool(obj, "is_indoor", true),
                    parseBool(obj, "has_ac", false),
                    parseStr(obj, "food_temp", "warm"),
                    parseStr(obj, "mood_tags", ""),
                    parseStr(obj, "weather_tags", ""),
                    parseStr(obj, "light_pref", "any"),
                    parseStr(obj, "user_vibe_tags", ""),
                    (float) parseDbl(obj, "base_rating", 4.5)
            ));
        }
        return list;
    }

    private static String parseStr(String o, String k, String def) {
        Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*\"([^\"]*)\"").matcher(o);
        return m.find() ? m.group(1) : def;
    }

    private static int parseInt(String o, String k, int def) {
        Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*(-?\\d+)").matcher(o);
        return m.find() ? Integer.parseInt(m.group(1)) : def;
    }

    private static double parseDbl(String o, String k, double def) {
        Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(o);
        return m.find() ? Double.parseDouble(m.group(1)) : def;
    }

    private static boolean parseBool(String o, String k, boolean def) {
        Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*(true|false)").matcher(o);
        return m.find() ? Boolean.parseBoolean(m.group(1)) : def;
    }
}
