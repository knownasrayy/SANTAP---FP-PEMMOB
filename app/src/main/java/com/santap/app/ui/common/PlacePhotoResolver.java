package com.santap.app.ui.common;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.santap.app.R;
import com.santap.app.data.model.Place;

import java.util.Locale;

/**
 * Pemilih foto kuliner lokal 100% offline (zero network dependency) untuk setiap POI SANTAP.
 * Memetakan nama & kategori tempat makan Surabaya ke aset foto editorial yang paling relevan.
 */
public final class PlacePhotoResolver {

    private PlacePhotoResolver() {
        // Utility class
    }

    @DrawableRes
    public static int resolvePhotoRes(@Nullable Place place) {
        if (place == null) {
            return R.drawable.photo_food_mie_ayam;
        }
        return resolvePhotoRes(place.getName(), place.getCategory(), place.getId());
    }

    @DrawableRes
    public static int resolvePhotoRes(@Nullable String name, @Nullable String category, int placeId) {
        String lowerName = name != null ? name.toLowerCase(Locale.ROOT) : "";
        String lowerCat = category != null ? category.toLowerCase(Locale.ROOT) : "";

        // 1. Rawon, Bakso, Soto Daging & hidangan kuah/lauk Nusantara agar kartu atas variatif
        if (lowerName.contains("rawon")
                || lowerName.contains("bakso")
                || lowerName.contains("soto daging")
                || lowerName.contains("bebek")
                || lowerName.contains("padang")
                || lowerName.contains("penyet")
                || lowerName.contains("sambel")
                || lowerName.contains("sambal")
                || lowerName.contains("geprek")
                || lowerName.contains("nasi")
                || lowerName.contains("warteg")
                || lowerName.contains("kantin")
                || lowerName.contains("angkringan")
                || lowerName.contains("sate")) {
            return R.drawable.photo_food_rawon;
        }

        // 2. Mie Ayam, Bakmi, Ramen, Soto Ayam, Bubur
        if (lowerName.contains("mie")
                || lowerName.contains("bakmi")
                || lowerName.contains("ramen")
                || lowerName.contains("soto")
                || lowerName.contains("bubur")
                || lowerCat.contains("bakmi")
                || lowerCat.contains("kuah")) {
            return R.drawable.photo_food_mie_ayam;
        }

        // 3. Kedai minuman dingin / es krim / coffee-to-go
        if (lowerName.contains("mixue")
                || lowerName.contains("ice")
                || lowerName.contains("gelato")
                || lowerName.contains("es ")
                || lowerName.contains("jus")
                || lowerName.contains("tuku")
                || lowerName.contains("fore")
                || lowerName.contains("kenangan")
                || lowerCat.contains("minum")) {
            return R.drawable.photo_food_cafe_bright;
        }

        // 4. Kafe nugas & specialty coffee (variasi antara 2 foto kafe agar grid terasa hidup)
        if (lowerName.contains("kopi")
                || lowerName.contains("kafe")
                || lowerName.contains("cafe")
                || lowerName.contains("coffee")
                || lowerName.contains("espresso")
                || lowerCat.contains("kafe")) {
            int variant = Math.abs(placeId) % 3;
            if (variant == 0) {
                return R.drawable.photo_food_cafe_hero;
            } else if (variant == 1) {
                return R.drawable.photo_food_cafe_bright;
            }
            return R.drawable.photo_food_cafe_warm;
        }

        // 5. Fallback berdasarkan kategori umum
        if (lowerCat.contains("warung") || lowerCat.contains("resto")) {
            return R.drawable.photo_food_rawon;
        }
        return R.drawable.photo_food_cafe_warm;
    }

    /**
     * Foto hero detail untuk PlaceDetailActivity (memberi sudut pandang hero khusus pada kafe utama).
     */
    @DrawableRes
    public static int resolveDetailHeroRes(@Nullable Place place) {
        if (place == null) {
            return R.drawable.photo_food_cafe_hero;
        }
        String lowerName = place.getName() != null ? place.getName().toLowerCase(Locale.ROOT) : "";
        String lowerCat = place.getCategory() != null ? place.getCategory().toLowerCase(Locale.ROOT) : "";
        if (lowerName.contains("kopi nalar") || lowerName.contains("historica") || lowerName.contains("caturra")) {
            return R.drawable.photo_food_cafe_hero;
        }
        if (lowerCat.contains("kafe")) {
            return R.drawable.photo_food_cafe_hero;
        }
        return resolvePhotoRes(place);
    }
}
