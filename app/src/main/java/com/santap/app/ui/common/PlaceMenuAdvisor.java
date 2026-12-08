package com.santap.app.ui.common;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.santap.app.data.model.Place;

import java.util.Locale;

/**
 * Penasihat menu andalan dan estimasi perjalanan multi-moda (jalan kaki vs motor)
 * berdasarkan karakter hidangan tempat makan serta kondisi cuaca Surabaya terkini.
 */
public final class PlaceMenuAdvisor {

    public static class MenuSuggestion {
        public final String signatureDish;
        public final String orderingTip;
        public final String addon1;
        public final String addon2;

        public MenuSuggestion(String signatureDish, String orderingTip, String addon1, String addon2) {
            this.signatureDish = signatureDish != null ? signatureDish : "";
            this.orderingTip = orderingTip != null ? orderingTip : "";
            this.addon1 = addon1 != null ? addon1 : "";
            this.addon2 = addon2 != null ? addon2 : "";
        }
    }

    private PlaceMenuAdvisor() {
        // Utility class
    }

    @NonNull
    public static MenuSuggestion suggestFor(@Nullable Place place, boolean isRaining, float tempC) {
        if (place == null) {
            return new MenuSuggestion(
                    "Paket Menu Andalan (~Rp20k)",
                    "Pilih sajian hangat bila cuaca sejuk atau minuman segar saat siang terik.",
                    "+ Es Teh Manis (~Rp5k)",
                    "+ Kerupuk Renyah"
            );
        }
        String name = place.getName() != null ? place.getName().toLowerCase(Locale.ROOT) : "";
        String cat = place.getCategory() != null ? place.getCategory().toLowerCase(Locale.ROOT) : "";

        if (name.contains("rawon") || name.contains("nasi cumi") || name.contains("cumi")) {
            return new MenuSuggestion(
                    "Rawon Empal + Telur Asin (~Rp34k)",
                    isRaining
                            ? "Minta kuah ekstra panas dan sambal terasi pisah biar makin nikmat disantap pas gerimis!"
                            : "Tambahkan perasan jeruk nipis dan tauge pendek supaya kuah kluwek terasa makin segar.",
                    "+ Es Teh Manis (~Rp6k)",
                    "+ Kerupuk Udang"
            );
        }
        if (name.contains("bakso") || name.contains("pentol")) {
            return new MenuSuggestion(
                    "Bakso Urat Campur + Gorengan (~Rp18k)",
                    isRaining
                            ? "Pesan kuah panas penuh dengan bawang goreng lebih banyak untuk hangatkan badan."
                            : "Racik sambal secukupnya dan tambah kecap manis biar gurih kaldunya makin keluar.",
                    "+ Tahu Bakso (~Rp4k)",
                    "+ Teh Hangat (~Rp4k)"
            );
        }
        if (name.contains("soto")) {
            return new MenuSuggestion(
                    "Soto Ayam / Daging + Koya Gurih (~Rp20k)",
                    isRaining
                            ? "Minta tambahan koya dan kuah hangat supaya makin mantap dimakan saat hujan."
                            : "Tambahkan perasan jeruk nipis dan telur setengah matang untuk rasa lebih kaya.",
                    "+ Sate Telur Puyuh (~Rp4k)",
                    "+ Es Jeruk (~Rp6k)"
            );
        }
        if (name.contains("bubur")) {
            return new MenuSuggestion(
                    "Bubur Ayam Spesial + Ati Ampela (~Rp16k)",
                    isRaining
                            ? "Pesan porsi hangat tanpa diaduk dulu agar suhunya tahan lebih lama."
                            : "Tambah cakwe dan kerupuk ekstra untuk tekstur gurih yang seimbang.",
                    "+ Sate Usus (~Rp3k)",
                    "+ Teh Tawar Hangat"
            );
        }
        if (name.contains("ramen") || name.contains("udon")) {
            return new MenuSuggestion(
                    "Chicken Katsu Ramen + Tamago (~Rp38k)",
                    isRaining
                            ? "Pilih kuah kaldu gurih pedas level sedang untuk teman santai saat hujan."
                            : "Tambah crispy nori dan ocha dingin supaya rasa kaldunya tetap ringan.",
                    "+ Gyoza Panggang (~Rp18k)",
                    "+ Cold Ocha (~Rp10k)"
            );
        }
        if (name.contains("gacoan")) {
            return new MenuSuggestion(
                    "Mie Suit / Hompimpa Level 2 + Udang Keju (~Rp22k)",
                    "Pesan dimsum pendamping di awal karena biasanya jadi menu favorit mahasiswa.",
                    "+ Udang Keju (~Rp11k)",
                    "+ Es Gobak Sodor (~Rp10k)"
            );
        }
        if (name.contains("mie") || name.contains("bakmi") || name.contains("pangsit")) {
            return new MenuSuggestion(
                    "Mie Ayam Jamur + Pangsit Rebus (~Rp18k)",
                    isRaining
                            ? "Minta kuah kaldu dipisah dan disajikan hangat agar mie tetap kenyal."
                            : "Tambahkan pangsit goreng renyah dan sedikit acar timun biar seimbang.",
                    "+ Bakso Kecil (~Rp5k)",
                    "+ Es Jeruk Nipis (~Rp6k)"
            );
        }
        if (name.contains("penyet") || name.contains("geprek") || name.contains("sambel")
                || name.contains("sambal") || name.contains("leko")) {
            return new MenuSuggestion(
                    "Ayam Penyet / Iga Sambal Bawang (~Rp22k)",
                    tempC >= 32f
                            ? "Pilih level pedas sedang dan pesan minuman dingin untuk menyeimbangkan rasa."
                            : "Minta sambal ulek dadakan dan nasi pulen hangat biar makin lahap.",
                    "+ Tempe & Tahu Penyet (~Rp6k)",
                    "+ Es Teh Kampul (~Rp5k)"
            );
        }
        if (name.contains("bebek")) {
            return new MenuSuggestion(
                    "Bebek Goreng Bumbu Hitam + Sambal Mangga (~Rp30k)",
                    "Cocok disantap dengan serundeng kremes hangat plus sambal pencit segar.",
                    "+ Ati Ampela Goreng (~Rp6k)",
                    "+ Es Jeruk Peras (~Rp7k)"
            );
        }
        if (name.contains("padang") || name.contains("rendang")) {
            return new MenuSuggestion(
                    "Nasi Rendang + Telur Barendo + Kuah Gulai (~Rp26k)",
                    "Minta bumbu rendang agak banyak dengan daun singkong dan sambal ijo segar.",
                    "+ Perkedel Kentang (~Rp5k)",
                    "+ Teh Tarik Dingin (~Rp8k)"
            );
        }
        if (name.contains("nasi goreng") || name.contains("nasgor") || name.contains("kantin")) {
            return new MenuSuggestion(
                    "Nasi Goreng Jawa + Telur Mata Sapi (~Rp18k)",
                    isRaining
                            ? "Enak dimakan selagi masih panas bersama acar timun dan kerupuk udang."
                            : "Bisa minta tingkat kepedasan pas selera biar tidak terlalu berminyak.",
                    "+ Telur Dadar Crispy (~Rp5k)",
                    "+ Teh Hangat / Es Teh"
            );
        }
        if (name.contains("sate") || name.contains("angkringan")) {
            return new MenuSuggestion(
                    "Sate Ayam / Taichan Bakar + Lontong (~Rp24k)",
                    "Pesan perasan jeruk limau ekstra supaya aroma bakaran terasa lebih segar.",
                    "+ Lontong Tambah (~Rp4k)",
                    "+ Wedang Jahe / Es Jeruk"
            );
        }
        if (name.contains("mixue") || name.contains("gelato") || name.contains("ice")
                || name.contains("zangrandi") || name.contains("es ") || name.contains("jus")) {
            return new MenuSuggestion(
                    "Artisan Gelato / Sundae Buah Segar (~Rp20k)",
                    tempC >= 31f
                            ? "Paling juara buat menurunkan gerah siang ini di ruangan ber-AC!"
                            : "Pilih kombinasi rasa buah dan teh dingin agar manisnya tetap ringan.",
                    "+ Jasmine Fruit Tea (~Rp16k)",
                    "+ Waffle Cone Renyah"
            );
        }
        if (name.contains("kopi") || name.contains("kafe") || name.contains("cafe")
                || name.contains("coffee") || name.contains("espresso")
                || name.contains("tuku") || name.contains("fore") || name.contains("kenangan")
                || cat.contains("kafe") || cat.contains("minum")) {
            return new MenuSuggestion(
                    "Es Kopi Susu Gula Aren + Pastry (~Rp28k)",
                    isRaining
                            ? "Cocok pilih versi hot latte atau coklat hangat sambil nugas santai di dalam ruangan."
                            : "Pesan versi iced dengan less sugar supaya fokus tetap awet untuk nugas.",
                    "+ Croissant Butter (~Rp18k)",
                    "+ Air Mineral Dingin"
            );
        }
        return new MenuSuggestion(
                "Paket Nasi Lauk Spesial Harian (~Rp17k)",
                isRaining
                        ? "Pilih lauk berkuah hangat atau gorengan baru angkat agar lebih nyaman saat hujan."
                        : "Padukan dengan sayur segar dan minuman dingin untuk makan siang praktis.",
                "+ Tahu / Tempe Goreng",
                "+ Es Teh Manis (~Rp5k)"
        );
    }

    public static int estimateWalkMinutes(double distanceMeters) {
        if (distanceMeters <= 0d) {
            return 1;
        }
        return Math.max(1, (int) Math.round(distanceMeters / 75.0d));
    }

    public static int estimateMotorMinutes(double distanceMeters, double osrmDurationSec) {
        if (osrmDurationSec > 0d) {
            return Math.max(1, (int) Math.round(osrmDurationSec / 60.0d));
        }
        if (distanceMeters <= 0d) {
            return 1;
        }
        return Math.max(1, (int) Math.round(distanceMeters / 350.0d));
    }

    @NonNull
    public static String buildWeatherTravelTip(boolean isRaining, float tempC) {
        if (isRaining) {
            return "Sedang gerimis, lebih nyaman naik motor atau siapkan payung";
        }
        if (tempC >= 32.0f) {
            return "Cuaca cukup terik, lebih nyaman naik motor atau cari jalur teduh";
        }
        return "Cuaca nyaman, cocok jalan kaki santai maupun naik motor";
    }
}
