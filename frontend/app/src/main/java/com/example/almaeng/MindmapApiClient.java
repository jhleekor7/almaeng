package com.example.almaeng;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Sends a topic to the local backend without blocking the Android UI thread. */
public final class MindmapApiClient {
    // Android emulator address for a server running on the development computer.
    private static final String API_URL = "http://10.0.2.2:8080/api/v1/mindmaps";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    public interface Callback {
        void onSuccess(MindmapData data);
        void onFailure(String message);
    }

    private MindmapApiClient() { }

    public static void createMindmap(String sourceText, int depth, Callback callback) {
        EXECUTOR.execute(() -> requestMindmap(sourceText, depth, callback));
    }

    private static void requestMindmap(String sourceText, int depth, Callback callback) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(API_URL).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(30000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");

            JSONObject request = new JSONObject();
            request.put("sourceText", sourceText);
            request.put("depth", depth);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(request.toString().getBytes(StandardCharsets.UTF_8));
            }

            int statusCode = connection.getResponseCode();
            InputStream responseStream = statusCode >= 200 && statusCode < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String responseBody = readBody(responseStream);
            JSONObject response = new JSONObject(responseBody);

            if (statusCode >= 200 && statusCode < 300) {
                callback.onSuccess(MindmapData.fromJson(response));
            } else {
                callback.onFailure(response.optString("message",
                        "서버 오류가 발생했습니다. (HTTP " + statusCode + ")"));
            }
        } catch (Exception exception) {
            String message = exception.getMessage();
            callback.onFailure(message == null || message.isEmpty()
                    ? "개념지도를 불러오지 못했습니다." : message);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readBody(InputStream stream) throws Exception {
        if (stream == null) return "{}";
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
        }
        return body.toString();
    }
}
