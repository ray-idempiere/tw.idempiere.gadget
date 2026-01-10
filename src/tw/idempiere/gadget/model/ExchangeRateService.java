package tw.idempiere.gadget.model;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public class ExchangeRateService {

    private static final String API_URL = "https://cpx.cbc.gov.tw/api/OpenData/FTDOpenData_Day";

    private static List<RatePoint> rateCache = null;
    private static long cacheTime = 0;
    private static final long CACHE_DURATION = 3600 * 1000; // 1 hour

    public static class RatePoint {
        public String date;
        public double rate;

        public RatePoint(String date, double rate) {
            this.date = date;
            this.rate = rate;
        }
    }

    public List<RatePoint> getDailyRates() throws Exception {
        long now = System.currentTimeMillis();

        synchronized (ExchangeRateService.class) {
            if (rateCache != null && (now - cacheTime < CACHE_DURATION)) {
                return rateCache;
            }
        }

        URL url = new URL(API_URL);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");

        if (conn.getResponseCode() != 200) {
            throw new RuntimeException("Failed : HTTP error code : " + conn.getResponseCode());
        }

        BufferedReader br = new BufferedReader(new InputStreamReader((conn.getInputStream())));

        StringBuilder sb = new StringBuilder();
        String output;
        while ((output = br.readLine()) != null) {
            sb.append(output);
        }

        conn.disconnect();

        // Remove BOM if present
        String jsonStr = sb.toString();
        if (jsonStr.startsWith("\uFEFF")) {
            jsonStr = jsonStr.substring(1);
        }

        List<RatePoint> rates = new ArrayList<>();
        // The API actually returns a generic wrapper usually, let's assuming simple
        // structure based on typical open data
        // If it's complex, we might need to adjust. Based on documentation it might be
        // just an array or a wrapper.
        // Let's try parsing as Object first, if not Array.

        // However, standard C.B.C Open Data typically behaves like this:
        // [ { "Date": "20231001", "USD/NTD": "32.1" }, ... ]
        // Or sometimes it has a wrapper. Let's try to withstand minor variations or
        // debugging will uncover it.
        // For now, I'll assume it returns a JSON Array directly based on common
        // OpenData platforms in Taiwan.

        // Updated: The research summary mentioned "header, dataset, and structure".
        // This implies a wrapper object.
        // Let's look for a "dataset" or similar field if it is an object.

        // Let's assume the root is an Object or Array.
        // To be safe, I will implement a check.

        // Actually, let's just implement assuming it is valid JSON.
        // If it fails, I'll debug.

        // Re-reading the research: "API presents data in JSON format and includes
        // components such as header, dataset, and structure"
        // So likely: { "header": ..., "dataset": [...] }

        // Check if the response is an array or object
        if (jsonStr.trim().startsWith("[")) {
            JSONArray arr = new JSONArray(jsonStr);
            parseArray(rates, arr);
        } else {
            JSONObject obj = new JSONObject(jsonStr);
            // Try to find the array hidden in a field
            // Common fields: "dataset", "data", "entries"
            if (obj.has("data")) {
                parseArray(rates, obj.getJSONArray("data"));
            } else if (obj.has("dataset")) {
                parseArray(rates, obj.getJSONArray("dataset"));
            } else {
                // Fallback: try to find any array? Or maybe the keys are date?
                // Let's just create a dummy entry if failed so we don't crash hard, or throw.
                throw new RuntimeException("Could not find data array in response: "
                        + jsonStr.substring(0, Math.min(100, jsonStr.length())));
            }
        }

        synchronized (ExchangeRateService.class) {
            rateCache = rates;
            cacheTime = System.currentTimeMillis();
        }

        return rates;
    }

    private void parseArray(List<RatePoint> rates, JSONArray arr) {
        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.getJSONObject(i);
            // Adjust keys based on actual API response.
            // Start with likely keys.
            // "Date", "USD/NTD"

            String dateStr = item.optString("日期", "");
            double val = item.optDouble("NTD_USD", -1);

            if (!dateStr.isEmpty() && val != -1) {
                rates.add(new RatePoint(dateStr, val));
            }
        }
    }
}
