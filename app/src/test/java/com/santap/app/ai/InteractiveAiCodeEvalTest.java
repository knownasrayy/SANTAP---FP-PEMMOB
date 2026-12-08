package com.santap.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.Place;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.data.remote.LlmRequestResponse;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic Code Evaluators (write-code-eval) grounded in real failure modes discovered
 * during SANTAP live error analysis (T01, T08, T18, T29, Rank #6 truncation, and adversarial probes).
 */
public class InteractiveAiCodeEvalTest {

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
    public void t08_negationJanganBaksoButuhMinumanDingin_doesNotSelectHotSoup() {
        MoodAnalysisInput input = makeInput(
                "stres",
                "kepala berasap gara-gara bug kodingan, kali ini jangan bakso dulu deh, butuh kafe ber-AC tenang sama minuman dingin",
                -7.2820, 112.7944, 34.0f, false, 1150.0f, true
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        assertEquals("cold_fresh", intent.preferredFoodTemp);
        assertFalse("Negated bakso must not tag kuah", intent.extraKeywords.contains("kuah"));

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        assertEquals("cold_fresh", ranked.get(0).place.foodTemp);
        assertNotEquals("hot_soup", ranked.get(0).place.foodTemp);
    }

    @Test
    public void t29_negationJanganTerlaluMahal_enforcesBudgetTier1Top1() {
        MoodAnalysisInput input = makeInput(
                "lelah",
                "badan capek pengen kuah hangat tapi jangan yang terlalu mahal dan jangan jauh-jauh dari posisi sekarang",
                -7.2575, 112.7521, 29.0f, false, 250.0f, true
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        assertEquals("hot_soup", intent.preferredFoodTemp);
        assertEquals(1, intent.maxPriceTier);
        assertTrue(intent.extraKeywords.contains("hemat"));

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        assertEquals(1, ranked.get(0).place.priceTier);
        assertEquals("hot_soup", ranked.get(0).place.foodTemp);
    }

    @Test
    public void t18_negationBatalNgopiGantiSoto_prioritizesHotSoupOverCafe() {
        MoodAnalysisInput input = makeInput(
                "lelah",
                "eh batal ngopi deh, perut malah laper dan capek banget, ganti ke soto atau bakso kuah hangat aja",
                -7.2820, 112.7944, 25.5f, false, 30.0f, false
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        assertEquals("hot_soup", intent.preferredFoodTemp);
        assertFalse("Negated ngopi must not inject kopi keyword", intent.extraKeywords.contains("kopi"));

        List<ScoredPlace> ranked = scorer.scoreAll(seedPlaces, input, intent);
        assertEquals("hot_soup", ranked.get(0).place.foodTemp);
    }

    @Test
    public void promptBuilder_includesAllSixCandidatesWithoutTruncatingRank6() {
        MoodAnalysisInput input = makeInput(
                "lelah", "capek hujan mau kuah hangat",
                -7.2820, 112.7944, 24.0f, true, 10.0f, false
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        List<ScoredPlace> top6 = scorer.scoreAll(seedPlaces, input, intent).subList(0, 6);

        String prompt = LlmRequestResponse.buildInteractiveUserPrompt(input, intent, top6, Collections.emptyList(), "");
        for (int i = 0; i < 6; i++) {
            int expectedId = top6.get(i).place.id;
            assertTrue("Prompt must include candidate rank #" + (i + 1) + " id=" + expectedId,
                    prompt.contains("- id=" + expectedId + " |"));
        }
    }

    @Test
    public void parseInteractiveResponse_acceptsQuotedIdsAndPlaceIdAlias() throws IOException {
        String rawEnvelope = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                + "\"{\\\"assistant_reply\\\":\\\"Hujan malam pas banget cari kuah hangat!\\\","
                + "\\\"place_reasons\\\":["
                + "{\\\"id\\\":\\\"2\\\",\\\"reason\\\":\\\"Kuah kaldu gurihnya langsung hangatkan badan.\\\"},"
                + "{\\\"place_id\\\":14,\\\"reason\\\":\\\"Rawon rempah pekat cocok untuk pulihkan energi.\\\"}"
                + "],"
                + "\\\"follow_ups\\\":[\\\"Cari lebih dekat\\\",\\\"Menu lebih hemat\\\",\\\"Tambah level pedas\\\"]}\"}]}}]}";

        LlmRequestResponse.InteractiveAiResponse parsed = LlmApiService.parseInteractiveResponseJson(rawEnvelope);
        assertTrue(parsed.fromLiveGemini);
        assertEquals(2, parsed.placeReasonsById.size());
        assertEquals("Kuah kaldu gurihnya langsung hangatkan badan.", parsed.placeReasonsById.get(2));
        assertEquals("Rawon rempah pekat cocok untuk pulihkan energi.", parsed.placeReasonsById.get(14));
        assertEquals(3, parsed.followUpPrompts.size());
    }

    @Test
    public void parseInteractiveResponse_acceptsObjectMapAndStripsFencesAndEmDash() throws IOException {
        String rawEnvelope = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                + "\"```json\\n{\\\"assistant_reply\\\":\\\"Siang terik \u2014 waktunya ngadem dulu!\\\","
                + "\\\"place_reasons\\\":{\\\"6\\\":\\\"Kafe adem \u2014 pas buat nugas tenang.\\\"},"
                + "\\\"follow_ups\\\":[\\\"Kafe buka 24 jam\\\",\\\"Cari kopi dingin\\\",\\\"Menu ramah kantong\\\",\\\"Opsi keempat harus dipotong\\\"]}\\n```\""
                + "}]}}]}";

        LlmRequestResponse.InteractiveAiResponse parsed = LlmApiService.parseInteractiveResponseJson(rawEnvelope);
        assertFalse("Em dash must be sanitized from reply", parsed.assistantReply.contains("\u2014"));
        assertEquals(1, parsed.placeReasonsById.size());
        assertFalse("Em dash must be sanitized from reason", parsed.placeReasonsById.get(6).contains("\u2014"));
        assertEquals("follow_ups must cap at 3 items", 3, parsed.followUpPrompts.size());
    }

    @Test
    public void parseInteractiveResponse_dropsHallucinatedIdsAndRealignsPositionalTypo() throws IOException {
        MoodAnalysisInput input = makeInput(
                "senang", "makan seru siang ini",
                -7.2820, 112.7944, 34.0f, false, 1200.0f, true
        );
        ParsedMoodIntent intent = offlineAnalyzer.analyze(input, false);
        List<ScoredPlace> top6 = scorer.scoreAll(seedPlaces, input, intent).subList(0, 6);

        // Simulasikan typo ID pada kandidat ke-5 (misal 15 padahal bukan bagian dari top6)
        int typoId = 999;
        StringBuilder reasonsJson = new StringBuilder("[");
        for (int i = 0; i < 6; i++) {
            if (i > 0) reasonsJson.append(",");
            int emittedId = (i == 4) ? typoId : top6.get(i).place.id;
            reasonsJson.append("{\\\"id\\\":").append(emittedId)
                    .append(",\\\"reason\\\":\\\"Alasan unik kandidat ke-").append(i + 1).append(".\\\"}");
        }
        reasonsJson.append("]");
        String rawEnvelope = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                + "\"{\\\"assistant_reply\\\":\\\"Siang cerah pas banget jajan enak!\\\","
                + "\\\"place_reasons\\\":" + reasonsJson
                + ",\\\"follow_ups\\\":[\\\"Cari yang dekat\\\",\\\"Menu hemat\\\",\\\"Tambah pedas\\\"]}\"}]}}]}";

        LlmRequestResponse.InteractiveAiResponse parsed = LlmApiService.parseInteractiveResponseJson(rawEnvelope, top6);
        assertFalse("Hallucinated ID 999 must never leak out", parsed.placeReasonsById.containsKey(typoId));
        assertEquals(6, parsed.placeReasonsById.size());
        assertEquals("Alasan unik kandidat ke-5.", parsed.placeReasonsById.get(top6.get(4).place.id));
    }

    @Test
    public void parseInteractiveResponse_throwsOnBrokenPayload() {
        try {
            LlmApiService.parseInteractiveResponseJson("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{broken\"}]}}]}");
            fail("Expected IOException for malformed interactive payload");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("assistant_reply"));
        }
    }

    private static MoodAnalysisInput makeInput(
            String emoji, String text, double lat, double lon,
            float tempC, boolean rain, float lux, boolean isDay
    ) {
        MoodAnalysisInput in = new MoodAnalysisInput();
        in.selectedEmoji = emoji;
        in.rawText = text;
        in.userLat = lat;
        in.userLon = lon;
        in.weatherTempC = tempC;
        in.isRaining = rain;
        in.ambientLux = lux;
        in.isDay = isDay;
        return in;
    }

    private static File resolveAssetFile(String repoRelativePath) {
        File direct = new File(repoRelativePath);
        if (direct.exists()) return direct;
        return new File(repoRelativePath.startsWith("app/") ? repoRelativePath.substring(4) : repoRelativePath);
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
