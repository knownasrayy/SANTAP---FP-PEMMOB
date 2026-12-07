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
        assertEquals(R.drawable.photo_food_rawon,
                PlacePhotoResolver.resolvePhotoRes("Rawon Setan Cabang Mulyosari", "Bakmi Kuah", 14));
        assertEquals(R.drawable.photo_food_mie_ayam,
                PlacePhotoResolver.resolvePhotoRes("Mie Ayam & Pangsit Cak Man Gebang", "Bakmi Kuah", 2));
        assertEquals(R.drawable.photo_food_cafe_bright,
                PlacePhotoResolver.resolvePhotoRes("Mixue Ice Cream & Tea Mulyosari", "Kedai Minum", 8));
        int cafePhoto = PlacePhotoResolver.resolvePhotoRes("Kopi Nalar Sukolilo", "Kafe", 11);
        assertTrue(cafePhoto == R.drawable.photo_food_cafe_warm
                || cafePhoto == R.drawable.photo_food_cafe_bright
                || cafePhoto == R.drawable.photo_food_cafe_hero);
        assertEquals(R.drawable.photo_food_mie_ayam, PlacePhotoResolver.resolvePhotoRes(null));
    }
}
