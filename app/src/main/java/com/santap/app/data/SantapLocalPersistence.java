package com.santap.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.santap.app.data.model.AiHistoryItem;
import com.santap.app.data.model.Place;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Persistensi lokal ringan berbasis SharedPreferences + JSON untuk memastikan
 * Favorit, Tag Suasana (user_vibe_tags), Pin Peta Kustom, dan Riwayat AI
 * tetap bertahan setelah aplikasi ditutup / cold-kill (BUG-SANTAP-001).
 */
public class SantapLocalPersistence {

    private static final String PREF_NAME = "santap_local_state_v1";
    private static final String KEY_FAVORITE_IDS = "favorite_place_ids";
    private static final String KEY_VIBE_TAGS_MAP = "place_vibe_tags_json";
    private static final String KEY_CUSTOM_PLACES = "custom_places_json";
    private static final String KEY_AI_HISTORY = "ai_history_json";
    private static final String KEY_TASTE_PROFILE = "personal_taste_profile_json";
    private static final int MAX_PERSISTED_HISTORY = 50;

    private final SharedPreferences prefs;

    public SantapLocalPersistence(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveFavorites(List<Place> places) {
        if (places == null) return;
        JSONArray arr = new JSONArray();
        for (Place p : places) {
            if (p != null && p.isFavorite()) {
                arr.put(p.getId());
            }
        }
        prefs.edit().putString(KEY_FAVORITE_IDS, arr.toString()).apply();
    }

    public Set<Integer> loadFavoriteIds() {
        Set<Integer> ids = new HashSet<>();
        String raw = prefs.getString(KEY_FAVORITE_IDS, "");
        if (raw == null || raw.isEmpty()) return ids;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                ids.add(arr.getInt(i));
            }
        } catch (Exception ignored) {
        }
        return ids;
    }

    public void saveVibeTags(List<Place> places) {
        if (places == null) return;
        try {
            JSONObject map = new JSONObject();
            for (Place p : places) {
                if (p == null) continue;
                JSONArray tagsArr = new JSONArray();
                for (String tag : p.getVibeTags()) {
                    if (tag != null && !tag.trim().isEmpty()) {
                        tagsArr.put(tag.trim());
                    }
                }
                map.put(String.valueOf(p.getId()), tagsArr);
            }
            prefs.edit().putString(KEY_VIBE_TAGS_MAP, map.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public Map<Integer, List<String>> loadVibeTagsMap() {
        Map<Integer, List<String>> result = new HashMap<>();
        String raw = prefs.getString(KEY_VIBE_TAGS_MAP, "");
        if (raw == null || raw.isEmpty()) return result;
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                int placeId = Integer.parseInt(k);
                JSONArray arr = obj.optJSONArray(k);
                List<String> tags = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        String t = arr.optString(i, "").trim();
                        if (!t.isEmpty()) tags.add(t);
                    }
                }
                result.put(placeId, tags);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public void saveCustomPlaces(List<Place> places) {
        if (places == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (Place p : places) {
                if (p == null) continue;
                // User-added map pins use IDs in [100, 999]
                if (p.getId() >= 100 && p.getId() < 1000) {
                    JSONObject obj = new JSONObject();
                    obj.put("id", p.getId());
                    obj.put("name", p.getName());
                    obj.put("category", p.getCategory());
                    obj.put("latitude", p.getLatitude());
                    obj.put("longitude", p.getLongitude());
                    obj.put("address", p.getAddress());
                    obj.put("priceTier", p.getPriceTier());
                    obj.put("isFavorite", p.isFavorite());
                    arr.put(obj);
                }
            }
            prefs.edit().putString(KEY_CUSTOM_PLACES, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public List<Place> loadCustomPlaces() {
        List<Place> result = new ArrayList<>();
        String raw = prefs.getString(KEY_CUSTOM_PLACES, "");
        if (raw == null || raw.isEmpty()) return result;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                Place p = new Place(
                        obj.optInt("id", 100 + i),
                        obj.optString("name", "Pin Kustom"),
                        obj.optString("category", "Tempat Umum"),
                        obj.optDouble("latitude", SantapRepository.DEFAULT_LAT),
                        obj.optDouble("longitude", SantapRepository.DEFAULT_LON),
                        obj.optString("address", "Surabaya"),
                        obj.optInt("priceTier", 1),
                        true,
                        false,
                        "neutral",
                        "santai,hemat,senang",
                        "day,night,rain,hot",
                        85,
                        "Lokasi ditandai manual dari peta (" + obj.optString("category", "Tempat Umum") + ")."
                );
                p.setFavorite(obj.optBoolean("isFavorite", false));
                result.add(p);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public void saveAiHistory(List<AiHistoryItem> history) {
        if (history == null) return;
        try {
            JSONArray arr = new JSONArray();
            int limit = Math.min(MAX_PERSISTED_HISTORY, history.size());
            for (int i = 0; i < limit; i++) {
                AiHistoryItem item = history.get(i);
                if (item == null) continue;
                JSONObject obj = new JSONObject();
                obj.put("timestampLabel", item.getTimestampLabel());
                obj.put("moodInput", item.getMoodInput());
                obj.put("weatherContext", item.getWeatherContext());
                obj.put("topRecommendation", item.getTopRecommendation());
                obj.put("topScore", item.getTopScore());
                arr.put(obj);
            }
            prefs.edit().putString(KEY_AI_HISTORY, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public List<AiHistoryItem> loadAiHistory() {
        List<AiHistoryItem> result = new ArrayList<>();
        String raw = prefs.getString(KEY_AI_HISTORY, "");
        if (raw == null || raw.isEmpty()) return result;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                result.add(new AiHistoryItem(
                        obj.optString("timestampLabel", ""),
                        obj.optString("moodInput", ""),
                        obj.optString("weatherContext", ""),
                        obj.optString("topRecommendation", ""),
                        obj.optInt("topScore", 0)
                ));
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public boolean hasPersistedHistory() {
        return prefs.contains(KEY_AI_HISTORY);
    }

    public void saveTasteCounts(Map<String, Integer> tasteCounts) {
        if (tasteCounts == null) return;
        try {
            JSONObject obj = new JSONObject();
            for (Map.Entry<String, Integer> entry : tasteCounts.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    obj.put(entry.getKey(), entry.getValue());
                }
            }
            prefs.edit().putString(KEY_TASTE_PROFILE, obj.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public Map<String, Integer> loadTasteCounts() {
        Map<String, Integer> result = new HashMap<>();
        String raw = prefs.getString(KEY_TASTE_PROFILE, "");
        if (raw == null || raw.isEmpty()) return result;
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                int v = obj.optInt(k, 0);
                if (v > 0) {
                    result.put(k, v);
                }
            }
        } catch (Exception ignored) {
        }
        return result;
    }
}
