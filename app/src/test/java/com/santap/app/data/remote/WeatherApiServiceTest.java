package com.santap.app.data.remote;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WeatherApiServiceTest {

    @Test
    public void buildEndpointUrl_formatsCoordinatesAndCurrentFields() {
        String url = WeatherApiService.buildEndpointUrl(-7.2820, 112.7944);
        assertTrue(url.startsWith("https://api.open-meteo.com/v1/forecast?"));
        assertTrue(url.contains("latitude=-7.28200"));
        assertTrue(url.contains("longitude=112.79440"));
        assertTrue(url.contains("current=temperature_2m,relative_humidity_2m,rain,weather_code,is_day"));
    }

    @Test
    public void parseWeatherJson_parsesRainyNightIgnoringCurrentUnits() throws IOException {
        String json = "{"
                + "\"latitude\":-7.25,"
                + "\"longitude\":112.75,"
                + "\"current_units\":{\"time\":\"iso8601\",\"temperature_2m\":\"°C\","
                + "\"relative_humidity_2m\":\"%\",\"rain\":\"mm\",\"weather_code\":\"wmo code\",\"is_day\":\"\"},"
                + "\"current\":{\"time\":\"2026-12-03T22:00\",\"interval\":900,"
                + "\"temperature_2m\":25.8,\"relative_humidity_2m\":86,\"rain\":1.2,"
                + "\"weather_code\":61,\"is_day\":0}"
                + "}";

        WeatherApiService.WeatherSnapshot snapshot = WeatherApiService.parseWeatherJson(json);

        assertEquals(25.8f, snapshot.tempC, 0.01f);
        assertEquals(86, snapshot.humidityPercent);
        assertEquals(1.2f, snapshot.rainMm, 0.01f);
        assertEquals(61, snapshot.weatherCode);
        assertTrue(snapshot.isRaining);
        assertFalse(snapshot.isDay);
        assertEquals("Hujan Ringan", snapshot.conditionLabel);
        assertEquals("26°C • Hujan Ringan", snapshot.getSummaryText());
        assertEquals("Malam", snapshot.getDayNightLabel());
        assertEquals(WeatherApiService.SOURCE_OPEN_METEO, snapshot.source);
    }

    @Test
    public void parseWeatherJson_parsesClearHotDay() throws IOException {
        String json = "{\"current\":{\"temperature_2m\":33.2,\"relative_humidity_2m\":58,"
                + "\"rain\":0.0,\"weather_code\":0,\"is_day\":1}}";

        WeatherApiService.WeatherSnapshot snapshot = WeatherApiService.parseWeatherJson(json);

        assertEquals(33.2f, snapshot.tempC, 0.01f);
        assertEquals(58, snapshot.humidityPercent);
        assertFalse(snapshot.isRaining);
        assertTrue(snapshot.isDay);
        assertEquals("Cerah", snapshot.conditionLabel);
        assertEquals("33°C • Cerah", snapshot.getSummaryText());
        assertEquals("Siang", snapshot.getDayNightLabel());
    }

    @Test
    public void mapWmoCodeToIndonesian_mapsDrizzleAndThunderstorm() {
        assertEquals("Gerimis", WeatherApiService.mapWmoCodeToIndonesian(53, 0.2f));
        assertEquals("Badai Petir", WeatherApiService.mapWmoCodeToIndonesian(95, 4.0f));
        assertTrue(WeatherApiService.isRainWeatherCode(53));
        assertTrue(WeatherApiService.isRainWeatherCode(95));
        assertFalse(WeatherApiService.isRainWeatherCode(3));
    }

    @Test(expected = IOException.class)
    public void parseWeatherJson_throwsOnMissingCurrentBlock() throws IOException {
        WeatherApiService.parseWeatherJson("{\"latitude\":-7.25}");
    }

    @Test
    public void parseWeatherJson_demotesTraceDrizzleNoiseWhenRainIsZero() throws IOException {
        // Payload nyata Open-Meteo Surabaya siang cerah/berawan yang sering menandai weather_code=51 dengan 0.03 mm
        String json = "{\"current\":{\"temperature_2m\":31.4,\"relative_humidity_2m\":68,"
                + "\"precipitation\":0.03,\"rain\":0.00,\"showers\":0.03,\"cloud_cover\":100,"
                + "\"weather_code\":51,\"is_day\":1}}";

        WeatherApiService.WeatherSnapshot snapshot = WeatherApiService.parseWeatherJson(json);

        assertFalse(snapshot.isRaining);
        assertEquals(3, snapshot.weatherCode);
        assertEquals("Berawan", snapshot.conditionLabel);
        assertEquals("31°C • Berawan", snapshot.getSummaryText());
    }

    @Test
    public void parseWeatherJson_preservesGenuineDrizzleWhenMeasuredRainExists() throws IOException {
        String json = "{\"current\":{\"temperature_2m\":25.0,\"relative_humidity_2m\":88,"
                + "\"precipitation\":0.45,\"rain\":0.35,\"showers\":0.10,\"cloud_cover\":95,"
                + "\"weather_code\":53,\"is_day\":1}}";

        WeatherApiService.WeatherSnapshot snapshot = WeatherApiService.parseWeatherJson(json);

        assertTrue(snapshot.isRaining);
        assertEquals(53, snapshot.weatherCode);
        assertEquals("Gerimis", snapshot.conditionLabel);
    }

    @Test
    public void parseWeatherJson_demotesGridDrizzleNoiseWhenHotDryAndPartlyCloudy() throws IOException {
        // Payload nyata Open-Meteo Surabaya sore 31.3C, kelembapan 64%, cloud_cover 41%, rain 0.13mm, code 53
        String json = "{\"current\":{\"temperature_2m\":31.3,\"relative_humidity_2m\":64,"
                + "\"precipitation\":0.13,\"rain\":0.13,\"showers\":0.00,\"cloud_cover\":41,"
                + "\"weather_code\":53,\"is_day\":1}}";

        WeatherApiService.WeatherSnapshot snapshot = WeatherApiService.parseWeatherJson(json);

        assertFalse(snapshot.isRaining);
        assertEquals(2, snapshot.weatherCode);
        assertEquals("Cerah Berawan", snapshot.conditionLabel);
        assertEquals("31°C • Cerah Berawan", snapshot.getSummaryText());
    }
}
