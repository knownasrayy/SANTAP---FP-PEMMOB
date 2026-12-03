package com.santap.app.data;

import com.santap.app.data.model.Place;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.util.GeoPoint;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Free, zero-API-key map services:
 * 1. Overpass API (OpenStreetMap) -> real nearby restaurants, cafes, warungs, and mosques
 * 2. Photon API (Komoot/OSM) -> fast geocoding / place search biased to user's location
 * 3. OSRM API -> real road routing polyline + distance & duration
 */
public class MapApiService {

    public static class WeatherResult {
        public final float temperatureC;
        public final int relativeHumidity;
        public final int weatherCode;
        public final boolean isDay;
        public final boolean isRaining;
        public final String summary;

        public WeatherResult(
                float temperatureC,
                int relativeHumidity,
                int weatherCode,
                boolean isDay,
                boolean isRaining,
                String summary
        ) {
            this.temperatureC = temperatureC;
            this.relativeHumidity = relativeHumidity;
            this.weatherCode = weatherCode;
            this.isDay = isDay;
            this.isRaining = isRaining;
            this.summary = summary;
        }
    }

    /**
     * Memuat cuaca real-time gratis tanpa API key dari Open-Meteo API (BUG-SANTAP-003).
     * Mengembalikan null jika offline/timeout agar aplikasi otomatis mempertahankan cache/fallback.
     */
    public static WeatherResult fetchOpenMeteoWeather(double lat, double lon) {
        try {
            String urlStr = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f"
                            + "&current=temperature_2m,relative_humidity_2m,weather_code,is_day&timezone=auto",
                    lat, lon);
            String body = httpGet(urlStr, 4000);
            if (body == null) return null;

            JSONObject root = new JSONObject(body);
            JSONObject current = root.optJSONObject("current");
            if (current == null) return null;

            float tempC = (float) current.optDouble("temperature_2m", 28.0);
            int humidity = current.optInt("relative_humidity_2m", 75);
            int code = current.optInt("weather_code", 0);
            boolean isDay = current.optInt("is_day", 1) == 1;
            boolean isRaining = isRainWmoCode(code);
            String condition = describeWmoCode(code);
            String summary = String.format(Locale.ROOT, "%.0f°C • %s", tempC, condition);
            return new WeatherResult(tempC, humidity, code, isDay, isRaining, summary);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isRainWmoCode(int code) {
        return (code >= 51 && code <= 67) || (code >= 80 && code <= 99);
    }

    private static String describeWmoCode(int code) {
        if (code == 0) return "Cerah";
        if (code >= 1 && code <= 3) return "Cerah Berawan";
        if (code == 45 || code == 48) return "Berkabut";
        if (code >= 51 && code <= 57) return "Gerimis";
        if (code >= 61 && code <= 65) return "Hujan Ringan";
        if (code >= 66 && code <= 67) return "Hujan Dingin";
        if (code >= 80 && code <= 82) return "Hujan Lebat";
        if (code >= 95 && code <= 99) return "Hujan Petir";
        return "Berawan";
    }

    public static class SearchResult {
        public final String name;
        public final String subtitle;
        public final double lat;
        public final double lon;

        public SearchResult(String name, String subtitle, double lat, double lon) {
            this.name = name;
            this.subtitle = subtitle;
            this.lat = lat;
            this.lon = lon;
        }
    }

    public static class RouteResult {
        public final List<GeoPoint> points;
        public final double distanceMeters;
        public final double durationSeconds;

        public RouteResult(List<GeoPoint> points, double distanceMeters, double durationSeconds) {
            this.points = points;
            this.distanceMeters = distanceMeters;
            this.durationSeconds = durationSeconds;
        }
    }

    public static List<Place> fetchNearbyOverpassPois(double lat, double lon, int radiusMeters, int startId) {
        List<Place> result = new ArrayList<>();
        try {
            String query = String.format(Locale.US,
                    "[out:json][timeout:12];(" +
                            "node[\"amenity\"~\"restaurant|cafe|fast_food|food_court|place_of_worship\"](around:%d,%.5f,%.5f);" +
                            ");out body 30;",
                    radiusMeters, lat, lon);
            String urlStr = "https://overpass-api.de/api/interpreter?data=" +
                    URLEncoder.encode(query, StandardCharsets.UTF_8.name());

            String body = httpGet(urlStr, 10000);
            if (body == null) return result;

            JSONObject root = new JSONObject(body);
            JSONArray elements = root.optJSONArray("elements");
            if (elements == null) return result;

            int idCounter = startId;
            for (int i = 0; i < elements.length(); i++) {
                JSONObject el = elements.getJSONObject(i);
                JSONObject tags = el.optJSONObject("tags");
                if (tags == null) continue;
                String name = tags.optString("name", "").trim();
                if (name.isEmpty()) continue;

                double pLat = el.optDouble("lat", 0);
                double pLon = el.optDouble("lon", 0);
                if (pLat == 0 && pLon == 0) continue;

                String amenity = tags.optString("amenity", "restaurant");
                String category;
                int priceTier = 1;
                boolean hasAc = false;
                String foodTemp = "warm";
                String moodTags = "lapar,hemat,santai";

                switch (amenity) {
                    case "cafe":
                        category = "Kafe";
                        priceTier = 2;
                        hasAc = true;
                        foodTemp = "cold_fresh";
                        moodTags = "stres,senang,santai";
                        break;
                    case "fast_food":
                        category = "Cepat Saji";
                        priceTier = 1;
                        hasAc = true;
                        moodTags = "lapar,hemat,senang";
                        break;
                    case "place_of_worship":
                        category = "Masjid / Ibadah";
                        priceTier = 1;
                        moodTags = "santai,stres";
                        break;
                    default:
                        category = "Resto / Warung";
                        priceTier = 2;
                        moodTags = "lapar,lelah,senang";
                        break;
                }

                String street = tags.optString("addr:street", "");
                String address = street.isEmpty()
                        ? String.format(Locale.US, "OpenStreetMap • %.4f, %.4f", pLat, pLon)
                        : street;

                Place place = new Place(
                        idCounter++,
                        name,
                        category,
                        pLat,
                        pLon,
                        address,
                        priceTier,
                        true,
                        hasAc,
                        foodTemp,
                        moodTags,
                        "day,night,rain,hot",
                        76 + (i % 18),
                        "Data lokasi nyata dari OpenStreetMap (" + category + ") di sekitar posisimu."
                );
                result.add(place);
                if (result.size() >= 25) break;
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public static List<SearchResult> searchPlacesPhoton(String query, double biasLat, double biasLon) {
        List<SearchResult> results = new ArrayList<>();
        try {
            String urlStr = String.format(Locale.US,
                    "https://photon.komoot.io/api/?q=%s&lat=%.5f&lon=%.5f&limit=6",
                    URLEncoder.encode(query, StandardCharsets.UTF_8.name()), biasLat, biasLon);

            String body = httpGet(urlStr, 6000);
            if (body == null) return results;

            JSONObject root = new JSONObject(body);
            JSONArray features = root.optJSONArray("features");
            if (features == null) return results;

            for (int i = 0; i < features.length(); i++) {
                JSONObject feature = features.getJSONObject(i);
                JSONObject geom = feature.getJSONObject("geometry");
                JSONArray coords = geom.getJSONArray("coordinates");
                double lon = coords.getDouble(0);
                double lat = coords.getDouble(1);

                JSONObject props = feature.getJSONObject("properties");
                String name = props.optString("name", "");
                String street = props.optString("street", "");
                String city = props.optString("city", props.optString("county", ""));
                if (name.isEmpty()) name = !street.isEmpty() ? street : query;

                StringBuilder sub = new StringBuilder();
                if (!street.isEmpty() && !street.equals(name)) sub.append(street);
                if (!city.isEmpty()) {
                    if (sub.length() > 0) sub.append(", ");
                    sub.append(city);
                }
                if (sub.length() == 0) {
                    sub.append(String.format(Locale.US, "%.4f, %.4f", lat, lon));
                }
                results.add(new SearchResult(name, sub.toString(), lat, lon));
            }
        } catch (Exception ignored) {
        }
        return results;
    }

    public static RouteResult fetchOsrmRoute(double startLat, double startLon, double endLat, double endLon) {
        try {
            String urlStr = String.format(Locale.US,
                    "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
                    startLon, startLat, endLon, endLat);
            String body = httpGet(urlStr, 8000);
            if (body == null) return null;

            JSONObject root = new JSONObject(body);
            if (!"Ok".equalsIgnoreCase(root.optString("code"))) return null;

            JSONArray routes = root.optJSONArray("routes");
            if (routes == null || routes.length() == 0) return null;

            JSONObject route = routes.getJSONObject(0);
            double distance = route.optDouble("distance", 0);
            double duration = route.optDouble("duration", 0);

            JSONObject geometry = route.getJSONObject("geometry");
            JSONArray coords = geometry.getJSONArray("coordinates");
            List<GeoPoint> points = new ArrayList<>(coords.length());
            for (int i = 0; i < coords.length(); i++) {
                JSONArray pair = coords.getJSONArray(i);
                double lon = pair.getDouble(0);
                double lat = pair.getDouble(1);
                points.add(new GeoPoint(lat, lon));
            }
            return new RouteResult(points, distance, duration);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String httpGet(String urlStr, int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "SANTAP-Android-App/1.0");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;

            BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
