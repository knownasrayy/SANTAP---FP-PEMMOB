package com.santap.app.data;

import com.santap.app.data.model.AiHistoryItem;
import com.santap.app.data.model.Place;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Local Single Source of Truth (SSOT) Repository for UI/UX & Seed Culinary POIs around Surabaya / ITS.
 */
public class SantapRepository {
    public static final double DEFAULT_LAT = -7.2820; // Kawasan Kampus ITS Sukolilo, Surabaya
    public static final double DEFAULT_LON = 112.7944;

    private static SantapRepository instance;
    private final List<Place> places = new ArrayList<>();
    private final List<AiHistoryItem> aiHistory = new ArrayList<>();
    private int nextPlaceId = 100;
    private Place pendingRoutePlace = null;

    private double currentLat = DEFAULT_LAT;
    private double currentLon = DEFAULT_LON;
    private String currentWeatherSummary = "26°C • Hujan Ringan";
    private String currentDayNight = "Malam";

    private SantapRepository() {
        seedPlaces();
        seedHistory();
    }

    public static synchronized SantapRepository getInstance() {
        if (instance == null) {
            instance = new SantapRepository();
        }
        return instance;
    }

    private void seedPlaces() {
        places.add(new Place(1, "Bakmi & Soto Hangat Cak Har", "Bakmi Kuah", -7.2841, 112.7921,
                "Jl. Arif Rahman Hakim No. 45, Keputih", 1, true, false, "hot_soup",
                "stres,lelah,hemat,lapar", "rain,cool,night", 92,
                "Cocok saat cuaca dingin/hujan & butuh makanan berkuah hangat ramah kantong."));
        places.add(new Place(2, "Kopi & Ruang Nugas Keputih", "Kafe", -7.2802, 112.7965,
                "Jl. Keputih Tegal Timur No. 18", 2, true, true, "warm",
                "stres,senang,santai", "rain,hot,day,night", 86,
                "Ruangan indoor ber-AC dengan pencahayaan nyaman untuk melepas penat."));
        places.add(new Place(3, "Warung Penyetan Mbak Yanti", "Warung", -7.2865, 112.7932,
                "Jl. Kejawan Putih Tambak No. 12", 1, true, false, "warm",
                "lapar,hemat,stres", "day,night,cool", 79,
                "Porsi mengenyangkan dan harga mahasiswa untuk mengatasi lapar berat."));
        places.add(new Place(4, "Es Teler & Gelato Segar Mulyosari", "Kedai Minum", -7.2755, 112.7918,
                "Jl. Raya Mulyosari No. 102", 2, true, true, "cold_fresh",
                "senang,stres", "hot,day", 68,
                "Minuman dingin menyegarkan dengan ruangan ber-AC, ideal saat siang terik."));
        places.add(new Place(5, "Mie Gacoan & Dimsum Sukolilo", "Resto", -7.2882, 112.7895,
                "Jl. Dr. Ir. H. Soekarno No. 77", 1, true, true, "warm",
                "senang,hemat,lapar", "day,night", 74,
                "Pilihan pedas populer dengan harga terjangkau dan area luas."));
        places.add(new Place(6, "Rawon & Empal Malam Gubeng", "Warung", -7.2788, 112.7850,
                "Jl. Kertajaya Indah Timur No. 29", 2, true, false, "hot_soup",
                "lelah,lapar", "rain,night,cool", 83,
                "Kuah hangat kaya rempah cocok untuk memulihkan energi di malam hari."));
        places.add(new Place(7, "Bistro Teras Kampus", "Resto", -7.2830, 112.7978,
                "Jl. Teknik Kimia No. 8, ITS", 3, true, true, "neutral",
                "senang,santai", "day,night,hot", 46,
                "Suasana tenang kelas premium untuk perayaan atau makan bersama."));
        places.add(new Place(8, "Wedang Ronde & Angkringan Pak Budi", "Kedai Minum", -7.2852, 112.7982,
                "Jl. Keputih Permai Blok A", 1, false, false, "hot_soup",
                "stres,lelah,hemat", "cool,night", 81,
                "Hangat, tenang, dan sangat hemat untuk bersantai di malam hari."));
        recalculateDistances();
    }

    private void seedHistory() {
        aiHistory.add(new AiHistoryItem("Hari ini, 19:40", "Lelah • \"pengen yang berkuah hangat & murah\"",
                "26°C • Hujan Ringan • Malam", "Bakmi & Soto Hangat Cak Har", 92));
        aiHistory.add(new AiHistoryItem("Kemarin, 12:15", "Stres • \"butuh tempat adem buat nugas\"",
                "33°C • Cerah Terik • Siang", "Kopi & Ruang Nugas Keputih", 88));
    }

    public Place getPendingRoutePlace() { return pendingRoutePlace; }
    public void setPendingRoutePlace(Place place) { this.pendingRoutePlace = place; }

    public int mergeOverpassPlaces(List<Place> fetched) {
        if (fetched == null || fetched.isEmpty()) return 0;
        int added = 0;
        for (Place incoming : fetched) {
            boolean duplicate = false;
            for (Place existing : places) {
                if (existing.getName().equalsIgnoreCase(incoming.getName())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                incoming.setDistanceMeters(haversineMeters(currentLat, currentLon,
                        incoming.getLatitude(), incoming.getLongitude()));
                places.add(incoming);
                added++;
            }
        }
        if (added > 0) {
            sortPlacesByDistance();
        }
        return added;
    }

    public List<Place> getPlaces() {
        return places;
    }

    public Place addCustomPlace(String name, String category, double lat, double lon,
                                String address, boolean favorite) {
        String safeAddress = (address == null || address.trim().isEmpty())
                ? String.format(java.util.Locale.US, "Titik Peta (%.4f, %.4f)", lat, lon)
                : address.trim();
        Place custom = new Place(
                nextPlaceId++,
                name.trim(),
                category,
                lat,
                lon,
                safeAddress,
                1,
                true,
                false,
                "neutral",
                "santai,hemat,senang",
                "day,night,rain,hot",
                85,
                "Lokasi ditandai manual dari peta (" + category + ")."
        );
        custom.setFavorite(favorite);
        custom.setDistanceMeters(haversineMeters(currentLat, currentLon, lat, lon));
        places.add(0, custom);
        return custom;
    }

    public Place getPlaceById(int id) {
        for (Place p : places) {
            if (p.getId() == id) return p;
        }
        return places.isEmpty() ? null : places.get(0);
    }

    public List<Place> getFavoritePlaces() {
        List<Place> favs = new ArrayList<>();
        for (Place p : places) {
            if (p.isFavorite()) favs.add(p);
        }
        return favs;
    }

    public List<AiHistoryItem> getAiHistory() {
        return aiHistory;
    }

    public void addAiHistory(AiHistoryItem item) {
        aiHistory.add(0, item);
    }

    public void updateLocation(double lat, double lon) {
        this.currentLat = lat;
        this.currentLon = lon;
        recalculateDistances();
    }

    public double getCurrentLat() { return currentLat; }
    public double getCurrentLon() { return currentLon; }

    public String getCurrentWeatherSummary() { return currentWeatherSummary; }
    public void setCurrentWeatherSummary(String summary) { this.currentWeatherSummary = summary; }

    public String getCurrentDayNight() { return currentDayNight; }
    public void setCurrentDayNight(String dayNight) { this.currentDayNight = dayNight; }

    public void recalculateDistances() {
        for (Place p : places) {
            double dist = haversineMeters(currentLat, currentLon, p.getLatitude(), p.getLongitude());
            p.setDistanceMeters(dist);
        }
        sortPlacesByDistance();
    }

    public void sortPlacesByDistance() {
        Collections.sort(places, (a, b) -> Double.compare(a.getDistanceMeters(), b.getDistanceMeters()));
    }

    public void shuffleAndScoreForMood(String mood, String promptText) {
        String lower = promptText != null ? promptText.toLowerCase() : "";
        for (Place p : places) {
            double dist = haversineMeters(currentLat, currentLon, p.getLatitude(), p.getLongitude());
            p.setDistanceMeters(dist);

            int score = 60;
            if (p.getMoodTags().contains(mood.toLowerCase())) score += 22;
            if (lower.contains("kuah") || lower.contains("hangat")) {
                if ("hot_soup".equals(p.getFoodTemp())) score += 14;
            }
            if (lower.contains("murah") || lower.contains("hemat")) {
                if (p.getPriceTier() == 1) score += 12;
            }
            if (lower.contains("kopi") || lower.contains("nugas") || lower.contains("adem")) {
                if (p.isHasAc()) score += 12;
            }
            if (p.getDistanceMeters() < 600) score += 5;
            score = Math.min(99, Math.max(35, score));
            p.setAiScore(score);
            p.setAiReason("Kecocokan Mood (" + mood + ") + Cuaca (" + currentWeatherSummary + ") + " + currentDayNight);
        }
        sortPlacesByDistance();
    }

    public void randomizeRecommendations() {
        Collections.shuffle(places);
        for (int i = 0; i < places.size(); i++) {
            Place p = places.get(i);
            int boosted = Math.max(45, 95 - (i * 6));
            p.setAiScore(boosted);
            p.setAiReason("Diacak ulang via Shake Detection • Konteks " + currentWeatherSummary + " (" + currentDayNight + ")");
        }
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }
}
