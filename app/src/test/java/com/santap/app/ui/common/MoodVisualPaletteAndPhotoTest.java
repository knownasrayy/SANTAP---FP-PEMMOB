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
}
