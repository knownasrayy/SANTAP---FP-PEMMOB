package com.santap.app.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.santap.app.R;

import org.junit.Test;

import java.util.Arrays;

public class MoodVisualPaletteAndPhotoTest {

    @Test
    public void resolveThemeMode_mapsAllMoodsDeterministically() {
        assertEquals(MoodVisualPalette.ThemeMode.CALM, MoodVisualPalette.resolveThemeMode("Stres"));
        assertEquals(MoodVisualPalette.ThemeMode.CALM, MoodVisualPalette.resolveThemeMode("nugas pusing"));
        assertEquals(MoodVisualPalette.ThemeMode.FRESH, MoodVisualPalette.resolveThemeMode("Senang"));
        assertEquals(MoodVisualPalette.ThemeMode.WARM, MoodVisualPalette.resolveThemeMode("Lelah"));
        assertEquals(MoodVisualPalette.ThemeMode.WARM, MoodVisualPalette.resolveThemeMode("Hemat"));
        assertEquals(MoodVisualPalette.ThemeMode.WARM, MoodVisualPalette.resolveThemeMode("Lapar"));
        assertEquals(MoodVisualPalette.ThemeMode.WARM, MoodVisualPalette.resolveThemeMode(null));
    }

    @Test
    public void mapColorMatrices_areDistinctAndValidForAllMoods() {
        float[] warmLight = MoodVisualPalette.buildMapTileColorMatrixValues(MoodVisualPalette.ThemeMode.WARM, false);
        float[] calmLight = MoodVisualPalette.buildMapTileColorMatrixValues(MoodVisualPalette.ThemeMode.CALM, false);
        float[] freshLight = MoodVisualPalette.buildMapTileColorMatrixValues(MoodVisualPalette.ThemeMode.FRESH, false);
        float[] warmDark = MoodVisualPalette.buildMapTileColorMatrixValues(MoodVisualPalette.ThemeMode.WARM, true);

        for (float[] m : new float[][]{warmLight, calmLight, freshLight, warmDark}) {
            assertEquals(20, m.length);
            for (float v : m) {
                assertFalse("Matrix value must be finite", Float.isNaN(v) || Float.isInfinite(v));
            }
        }
        assertFalse(Arrays.equals(warmLight, calmLight));
        assertFalse(Arrays.equals(warmLight, freshLight));
        assertFalse(Arrays.equals(calmLight, freshLight));
        assertFalse(Arrays.equals(warmLight, warmDark));
    }

    @Test
    public void paletteSpecs_haveDarkChromeForCalmMood() {
        MoodVisualPalette.PaletteSpec calm = MoodVisualPalette.forMode(MoodVisualPalette.ThemeMode.CALM, false);
        MoodVisualPalette.PaletteSpec warm = MoodVisualPalette.forMode(MoodVisualPalette.ThemeMode.WARM, false);
        MoodVisualPalette.PaletteSpec fresh = MoodVisualPalette.forMode(MoodVisualPalette.ThemeMode.FRESH, false);

        assertTrue(calm.isDarkMapChrome);
        assertFalse(warm.isDarkMapChrome);
        assertFalse(fresh.isDarkMapChrome);
        assertNotEquals(calm.routeLineColor, warm.routeLineColor);
        assertNotEquals(fresh.routeLineColor, warm.routeLineColor);
    }

    @Test
    public void placePhotoResolver_mapsDistinctCulinaryCategories() {
        assertEquals(R.drawable.photo_food_bakso,
                PlacePhotoResolver.resolvePhotoRes("Bakso Pak Djo Keputih", "Bakmi Kuah", 1));
        assertEquals(R.drawable.photo_food_soto,
                PlacePhotoResolver.resolvePhotoRes("Soto Ayam Lamongan Cak Har Arief Rahman Hakim", "Bakmi Kuah", 7));
        assertEquals(R.drawable.photo_food_rawon,
                PlacePhotoResolver.resolvePhotoRes("Rawon Setan Cabang Mulyosari", "Bakmi Kuah", 14));
        assertEquals(R.drawable.photo_food_mie_ayam,
                PlacePhotoResolver.resolvePhotoRes("Mie Ayam & Pangsit Cak Man Gebang", "Bakmi Kuah", 2));
        assertEquals(R.drawable.photo_food_ramen,
                PlacePhotoResolver.resolvePhotoRes("Ramen Ya! Galaxy Mall Surabaya", "Bakmi Kuah", 16));
        assertEquals(R.drawable.photo_food_penyetan,
                PlacePhotoResolver.resolvePhotoRes("Penyetan Mbak Yanti Gebang", "Warung", 4));
        assertEquals(R.drawable.photo_food_bebek,
                PlacePhotoResolver.resolvePhotoRes("Warung Bebek Sinjay Klampis", "Resto", 12));
        assertEquals(R.drawable.photo_food_nasgor,
                PlacePhotoResolver.resolvePhotoRes("Nasi Goreng Jancuk & Jawa Gebang", "Warung", 9));
        assertEquals(R.drawable.photo_food_sate,
                PlacePhotoResolver.resolvePhotoRes("Sate Taichan Senayan Kertajaya", "Resto", 19));
        assertEquals(R.drawable.photo_food_dessert,
                PlacePhotoResolver.resolvePhotoRes("Mixue Ice Cream & Tea Mulyosari", "Kedai Minum", 8));
        int cafePhoto = PlacePhotoResolver.resolvePhotoRes("Kopi Nalar Sukolilo", "Kafe", 11);
        assertTrue(cafePhoto == R.drawable.photo_food_cafe_warm
                || cafePhoto == R.drawable.photo_food_cafe_bright
                || cafePhoto == R.drawable.photo_food_cafe_hero);
        assertEquals(R.drawable.photo_food_mie_ayam, PlacePhotoResolver.resolvePhotoRes(null));
    }

    @Test
    public void aiInteractiveFeedback_buildsContextualMessagesSafely() {
        com.santap.app.data.model.Place sample = new com.santap.app.data.model.Place(
                2, "Mie Ayam & Pangsit Cak Man Gebang", "Bakmi Kuah", -7.2811, 112.7879,
                "Jl. Gebang Lor No. 42", 1, true, false, "hot_soup",
                "lelah,stres,hemat", "rain,night", 94, "Kuah hangat"
        );
        String stresNotif = AiInteractiveFeedback.buildCardTapNotification(sample, "Stres", false);
        assertTrue(stresNotif.contains("SANTAP AI"));
        assertTrue(stresNotif.contains("94%"));

        String greeting = AiInteractiveFeedback.buildDetailGreeting(sample, "Stres", true);
        assertTrue(greeting.contains("Stres"));
        assertTrue(greeting.contains("hujan"));

        String ack = AiInteractiveFeedback.buildPositiveFeedbackAck(sample);
        assertTrue(ack.contains("Cocok AI"));

        String pinInsight = AiInteractiveFeedback.buildMapPinInsight(sample, "Lelah");
        assertTrue(pinInsight.contains("AI (Lelah)"));
        assertTrue(AiInteractiveFeedback.buildCardTapNotification(null, null, false).contains("SANTAP AI"));
    }

    @Test
    public void llmApiService_parsesInteractiveGeminiJsonEnvelope() throws Exception {
        String envelope = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                + "\"{\\\"assistant_reply\\\":\\\"Ikut senang dengernya! Siang 33\\u00b0C begini paling pas ngadem.\\\", "
                + "\\\"place_reasons\\\":[{\\\"id\\\":8,\\\"reason\\\":\\\"Es krim dingin & AC adem bikin mood happy makin maksimal!\\\"},"
                + "{\\\"id\\\":11,\\\"reason\\\":\\\"Tempat kopi nyaman buat santai bareng teman siang ini.\\\"}],"
                + "\\\"follow_ups\\\":[\\\"Cari yang lebih dekat\\\",\\\"Pengen makanan pedas\\\",\\\"Ada dessert lain?\\\"]}\"}]}}]}";

        com.santap.app.data.remote.LlmRequestResponse.InteractiveAiResponse parsed =
                com.santap.app.data.remote.LlmApiService.parseInteractiveResponseJson(envelope);

        assertTrue(parsed.fromLiveGemini);
        assertTrue(parsed.assistantReply.contains("33°C"));
        assertEquals(2, parsed.placeReasonsById.size());
        assertTrue(parsed.placeReasonsById.get(8).contains("Es krim"));
        assertTrue(parsed.placeReasonsById.get(11).contains("kopi"));
        assertEquals(3, parsed.followUpPrompts.size());
        assertEquals("Cari yang lebih dekat", parsed.followUpPrompts.get(0));
    }

    @Test
    public void placeMenuAdvisor_suggestsMenuAndDualEtaCorrectly() {
        com.santap.app.data.model.Place rawon = new com.santap.app.data.model.Place(
                14, "Rawon Setan Cabang Mulyosari", "Bakmi Kuah", -7.2742, 112.7978,
                "Jl. Raya Mulyosari No. 158", 2, true, true, "hot_soup",
                "senang,lapar", "rain,cool", 94, "Kuah rawon hangat"
        );
        PlaceMenuAdvisor.MenuSuggestion rainMenu = PlaceMenuAdvisor.suggestFor(rawon, true, 26.0f);
        assertTrue(rainMenu.signatureDish.contains("Rawon"));
        assertTrue(rainMenu.orderingTip.toLowerCase(java.util.Locale.ROOT).contains("kuah"));
        assertFalse(rainMenu.addon1.isEmpty());
        assertFalse(rainMenu.addon2.isEmpty());

        assertEquals(13, PlaceMenuAdvisor.estimateWalkMinutes(956));
        assertEquals(3, PlaceMenuAdvisor.estimateMotorMinutes(956, 170));
        assertTrue(PlaceMenuAdvisor.buildWeatherTravelTip(true, 26f).contains("motor"));
        assertTrue(PlaceMenuAdvisor.buildWeatherTravelTip(false, 33f).contains("terik"));
    }

    @Test
    public void sharePlaceHelper_formatsWhatsappReadyMessageWithoutEmDash() {
        com.santap.app.data.model.Place bakso = new com.santap.app.data.model.Place(
                1, "Bakso Pak Djo Keputih", "Bakmi Kuah", -7.2912, 112.8021,
                "Keputih", 1, true, false, "hot_soup",
                "lelah", "rain", 92, "Kuah hangat gurih"
        );
        String msg = SharePlaceHelper.buildShareMessage(bakso, "Lelah", true);
        assertTrue(msg.contains("Bakso Pak Djo Keputih"));
        assertTrue(msg.contains("https://maps.google.com/?q=-7.291200,112.802100"));
        assertTrue(msg.contains("92%"));
        assertFalse(msg.contains("\u2014"));
    }

    @Test
    public void moodInsightAnalyzer_computesDominantMoodCategoryAndReplay() {
        java.util.List<com.santap.app.data.model.AiHistoryItem> history = java.util.Arrays.asList(
                new com.santap.app.data.model.AiHistoryItem("Hari ini", "Stres • \"pengen kuah pedas\"", "31°C", "Rawon Setan", 94),
                new com.santap.app.data.model.AiHistoryItem("Kemarin", "Stres • \"butuh kafe\"", "33°C", "Nakoa Cafe", 88),
                new com.santap.app.data.model.AiHistoryItem("2 hari lalu", "Senang", "30°C", "Gelato", 90)
        );
        com.santap.app.data.model.Place fav1 = new com.santap.app.data.model.Place(
                1, "Bakso Pak Djo", "Bakmi Kuah", -7.29, 112.80, "Keputih", 1, true, false,
                "hot_soup", "stres", "rain", 92, "Kuah");
        MoodInsightAnalyzer.InsightSummary summary = MoodInsightAnalyzer.analyze(
                history, java.util.Collections.singletonList(fav1), "Kuah Hangat • Ber-AC (2x)");

        assertEquals("Stres", summary.dominantMood);
        assertEquals(2, summary.dominantMoodCount);
        assertEquals("Bakmi Kuah", summary.topCategory);
        assertEquals(91, summary.avgMatchScore);
        assertEquals("Stres", summary.lastSessionMood);
        assertEquals("pengen kuah pedas", summary.lastSessionPrompt);
        assertTrue(summary.summaryText.contains("Kuah Hangat"));
    }
}
