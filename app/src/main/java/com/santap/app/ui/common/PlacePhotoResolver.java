package com.santap.app.ui.common;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.santap.app.R;
import com.santap.app.data.model.Place;

import java.util.Locale;

/**
 * Pemilih foto kuliner lokal 100% offline (zero network dependency) untuk setiap tempat makan SANTAP.
 * Memetakan nama & kategori tempat makan Surabaya ke 13 aset foto kuliner autentik yang sesuai jenis menu.
 */
public final class PlacePhotoResolver {

    private static final int[] GENERIC_FOOD_PHOTOS = new int[]{
            R.drawable.photo_food_penyetan,
            R.drawable.photo_food_nasgor,
            R.drawable.photo_food_soto,
            R.drawable.photo_food_bakso,
            R.drawable.photo_food_bebek,
            R.drawable.photo_food_sate
    };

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

        // 1. Bakso
        if (lowerName.contains("bakso") || lowerName.contains("pentol")) {
            return R.drawable.photo_food_bakso;
        }

        // 2. Rawon & hidangan kuah hitam (Nasi Cumi)
        if (lowerName.contains("rawon") || lowerName.contains("nasi cumi") || lowerName.contains("cumi")) {
            return R.drawable.photo_food_rawon;
        }

        // 3. Soto & Bubur Ayam
        if (lowerName.contains("soto") || lowerName.contains("bubur")) {
            return R.drawable.photo_food_soto;
        }

        // 4. Ramen Jepang
        if (lowerName.contains("ramen") || lowerName.contains("udon")) {
            return R.drawable.photo_food_ramen;
        }

        // 5. Mie Ayam, Bakmi, Mie Gacoan
        if (lowerName.contains("mie") || lowerName.contains("bakmi") || lowerName.contains("pangsit")) {
            return R.drawable.photo_food_mie_ayam;
        }

        // 6. Sate & Angkringan tusuk
        if (lowerName.contains("sate") || lowerName.contains("angkringan")) {
            return R.drawable.photo_food_sate;
        }

        // 7. Nasi Goreng
        if (lowerName.contains("nasi goreng") || lowerName.contains("nasgor") || lowerName.contains("kantin")) {
            return R.drawable.photo_food_nasgor;
        }

        // 8. Bebek Goreng & Nasi Padang
        if (lowerName.contains("bebek") || lowerName.contains("padang") || lowerName.contains("rendang")) {
            return R.drawable.photo_food_bebek;
        }

        // 9. Penyetan, Ayam Geprek, Sambelan, Warteg, Warung Leko
        if (lowerName.contains("penyet")
                || lowerName.contains("geprek")
                || lowerName.contains("sambel")
                || lowerName.contains("sambal")
                || lowerName.contains("leko")
                || lowerName.contains("warteg")
                || lowerName.contains("ayam")) {
            return R.drawable.photo_food_penyetan;
        }

        // 10. Es Krim, Gelato, Es Teller, Jus, Mixue, Teh/Dessert
        if (lowerName.contains("mixue")
                || lowerName.contains("ice")
                || lowerName.contains("gelato")
                || lowerName.contains("zangrandi")
                || lowerName.contains("es ")
                || lowerName.contains("jus")
                || lowerName.contains("boba")
                || lowerName.contains("dessert")
                || lowerName.contains("tea")) {
            return R.drawable.photo_food_dessert;
        }

        // 11. Kedai kopi cepat saji / coffee-to-go
        if (lowerName.contains("tuku")
                || lowerName.contains("fore")
                || lowerName.contains("kenangan")) {
            return R.drawable.photo_food_cafe_bright;
        }

        // 12. Kafe nugas & specialty coffee (variasi 3 foto kafe)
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

        // 13. Fallback berdasarkan kategori umum (bervariasi deterministik per tempat)
        if (lowerCat.contains("minum")) {
            return R.drawable.photo_food_dessert;
        }
        if (lowerCat.contains("bakmi") || lowerCat.contains("kuah")) {
            return Math.abs(placeId) % 2 == 0
                    ? R.drawable.photo_food_soto
                    : R.drawable.photo_food_bakso;
        }
        if (lowerCat.contains("warung") || lowerCat.contains("resto")) {
            return GENERIC_FOOD_PHOTOS[Math.abs(placeId) % GENERIC_FOOD_PHOTOS.length];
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
        if (lowerName.contains("kopi nalar") || lowerName.contains("titik koma") || lowerName.contains("tropikal") || lowerName.contains("jokopi") || lowerName.contains("historica") || lowerName.contains("caturra")) {
            return R.drawable.photo_food_cafe_hero;
        }
        if (lowerCat.contains("kafe")) {
            return R.drawable.photo_food_cafe_hero;
        }
        return resolvePhotoRes(place);
    }
}
