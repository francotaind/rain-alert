package com.sca.rainalert;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Talks to Open-Meteo (https://open-meteo.com): free, no API key, no sign-up.
 * Uses the 15-minute forecast for the next hour plus the hourly precipitation probability.
 */
final class WeatherClient {

    static final class Result {
        boolean rainingNow;
        boolean rainWithinHour;
        /** Minutes from now until the first rainy 15-minute slot, or -1. */
        int minutesUntilRain = -1;
        double expectedMm;
        int maxProbability;
        String summary;
    }

    static Result check(double lat, double lon, int probThreshold) throws IOException, JSONException {
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&current=precipitation,rain,showers"
                        + "&minutely_15=precipitation"
                        + "&hourly=precipitation_probability,precipitation"
                        + "&forecast_minutely_15=8&forecast_hours=3"
                        + "&timeformat=unixtime&timezone=auto",
                lat, lon);
        JSONObject json = new JSONObject(get(url));
        long now = System.currentTimeMillis() / 1000L;
        long horizon = now + 3600;
        Result r = new Result();

        JSONObject current = json.optJSONObject("current");
        if (current != null) {
            r.rainingNow = current.optDouble("precipitation", 0) >= 0.1
                    || current.optDouble("rain", 0) >= 0.1
                    || current.optDouble("showers", 0) >= 0.1;
        }

        // 15-minute slots: precipitation (mm) summed over each slot.
        JSONObject m15 = json.optJSONObject("minutely_15");
        if (m15 != null) {
            JSONArray t = m15.getJSONArray("time");
            JSONArray p = m15.getJSONArray("precipitation");
            for (int i = 0; i < t.length(); i++) {
                long start = t.getLong(i);
                long end = start + 900;
                if (end <= now || start >= horizon) continue;
                double mm = p.isNull(i) ? 0 : p.getDouble(i);
                if (mm >= 0.1) {
                    r.expectedMm += mm;
                    if (r.minutesUntilRain < 0) {
                        r.minutesUntilRain = (int) Math.max(0, (start - now) / 60);
                    }
                }
            }
        }

        // Hourly probability for the hours that overlap the next 60 minutes.
        JSONObject hourly = json.optJSONObject("hourly");
        if (hourly != null) {
            JSONArray t = hourly.getJSONArray("time");
            JSONArray prob = hourly.getJSONArray("precipitation_probability");
            for (int i = 0; i < t.length(); i++) {
                long start = t.getLong(i);
                if (start + 3600 <= now || start >= horizon) continue;
                if (!prob.isNull(i)) r.maxProbability = Math.max(r.maxProbability, prob.getInt(i));
            }
        }

        r.rainWithinHour = r.minutesUntilRain >= 0 || r.maxProbability >= probThreshold;

        if (r.rainingNow) {
            r.summary = "It is raining now.";
        } else if (r.minutesUntilRain >= 0) {
            r.summary = String.format(Locale.US,
                    "Rain expected in about %d min (%.1f mm, %d%% chance).",
                    r.minutesUntilRain, r.expectedMm, r.maxProbability);
        } else if (r.rainWithinHour) {
            r.summary = String.format(Locale.US,
                    "%d%% chance of rain in the next hour.", r.maxProbability);
        } else {
            r.summary = String.format(Locale.US,
                    "No rain expected in the next hour (%d%% chance).", r.maxProbability);
        }
        return r;
    }

    private static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "RainAlert-Android/1.0");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    private WeatherClient() {}
}
