package com.example.almaeng;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads and submits quizzes for a concept-map node. */
public final class QuizApiClient {
    private static final String API_BASE = "http://10.0.2.2:8080/api/v1";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    public interface QuestionsCallback {
        void onSuccess(List<Question> questions);
        void onFailure(String message);
    }

    public interface AttemptCallback {
        void onSuccess(AttemptResult result);
        void onFailure(String message);
    }

    public static final class Question {
        public final long id;
        public final String text;
        public final List<Option> options;

        private Question(long id, String text, List<Option> options) {
            this.id = id;
            this.text = text;
            this.options = options;
        }
    }

    public static final class Option {
        public final long id;
        public final String text;

        private Option(long id, String text) {
            this.id = id;
            this.text = text;
        }
    }

    public static final class AttemptResult {
        public final boolean correct;
        public final String correctOptionText;
        public final String explanation;
        public final String learningStatus;

        private AttemptResult(boolean correct, String correctOptionText, String explanation,
                              String learningStatus) {
            this.correct = correct;
            this.correctOptionText = correctOptionText;
            this.explanation = explanation;
            this.learningStatus = learningStatus;
        }
    }

    private QuizApiClient() { }

    public static void getQuestions(long nodeId, QuestionsCallback callback) {
        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(API_BASE + "/nodes/" + nodeId + "/quizzes");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(120000);
                connection.setRequestProperty("Accept", "application/json");

                int statusCode = connection.getResponseCode();
                InputStream responseStream = statusCode >= 200 && statusCode < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                String body = readBody(responseStream);
                if (statusCode < 200 || statusCode >= 300) {
                    callback.onFailure(readError(body, statusCode));
                    return;
                }

                JSONArray array = new JSONArray(body);
                List<Question> questions = new ArrayList<>();
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.getJSONObject(i);
                    JSONArray optionArray = item.optJSONArray("options");
                    List<Option> options = new ArrayList<>();
                    if (optionArray != null) {
                        for (int j = 0; j < optionArray.length(); j++) {
                            JSONObject option = optionArray.getJSONObject(j);
                            options.add(new Option(option.getLong("optionId"),
                                    option.optString("optionText", "")));
                        }
                    }
                    questions.add(new Question(item.getLong("questionId"),
                            item.optString("questionText", ""), options));
                }
                callback.onSuccess(questions);
            } catch (Exception exception) {
                callback.onFailure(errorMessage(exception));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    public static void submitAnswer(long questionId, long selectedOptionId,
                                    AttemptCallback callback) {
        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(API_BASE + "/quizzes/" + questionId + "/attempts");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(120000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                connection.setRequestProperty("Accept", "application/json");

                JSONObject request = new JSONObject();
                request.put("selectedOptionId", selectedOptionId);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(request.toString().getBytes(StandardCharsets.UTF_8));
                }

                int statusCode = connection.getResponseCode();
                InputStream responseStream = statusCode >= 200 && statusCode < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                String body = readBody(responseStream);
                if (statusCode < 200 || statusCode >= 300) {
                    callback.onFailure(readError(body, statusCode));
                    return;
                }

                JSONObject response = new JSONObject(body);
                callback.onSuccess(new AttemptResult(
                        response.optBoolean("correct"),
                        response.optString("correctOptionText", ""),
                        response.optString("explanation", ""),
                        response.optString("learningStatus", "UNCHECKED")));
            } catch (Exception exception) {
                callback.onFailure(errorMessage(exception));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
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

    private static String readError(String body, int statusCode) {
        try {
            return new JSONObject(body).optString("message",
                    "서버 오류가 발생했습니다. (HTTP " + statusCode + ")");
        } catch (Exception ignored) {
            return "서버 오류가 발생했습니다. (HTTP " + statusCode + ")";
        }
    }

    private static String errorMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isEmpty()
                ? "퀴즈를 불러오지 못했습니다." : message;
    }
}
