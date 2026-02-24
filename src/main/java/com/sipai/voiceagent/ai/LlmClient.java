package com.sipai.voiceagent.ai;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sipai.voiceagent.config.AppConfig;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * OpenAI/Groq Chat Completion API client.
 * Maintains per-call conversation history.
 */
public class LlmClient {
    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);

    private final OkHttpClient httpClient;
    private final AppConfig config;
    private final Gson gson = new Gson();

    // Per-call conversation history
    private final ConcurrentHashMap<String, List<JsonObject>> conversationHistory = new ConcurrentHashMap<>();

    public LlmClient(AppConfig config) {
        this.config = config;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    /**
     * Send user message to LLM and get a response.
     *
     * @param callId  Call identifier for conversation tracking
     * @param userText User's transcribed speech
     * @return LLM response text, or null on failure
     */
    public String chat(String callId, String userText) {
        String url = config.getApiBaseUrl() + "/chat/completions";

        // Get or create conversation history
        List<JsonObject> history = conversationHistory.computeIfAbsent(callId, k -> {
            List<JsonObject> h = new ArrayList<>();
            JsonObject systemMsg = new JsonObject();
            systemMsg.addProperty("role", "system");
            systemMsg.addProperty("content", config.getSystemPrompt());
            h.add(systemMsg);
            return h;
        });

        // Add user message
        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", userText);
        history.add(userMsg);

        // Build request
        JsonArray messages = new JsonArray();
        for (JsonObject msg : history) {
            messages.add(msg);
        }

        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", config.getLlmModel());
        requestBody.add("messages", messages);
        requestBody.addProperty("max_tokens", 256);
        requestBody.addProperty("temperature", 0.7);

        RequestBody body = RequestBody.create(
                gson.toJson(requestBody), MediaType.parse("application/json"));

        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + config.getApiKey())
                .header("Content-Type", "application/json")
                .post(body)
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "no body";
                log.error("LLM API error: {} - {}", response.code(), errorBody);
                return null;
            }

            String responseBody = response.body().string();
            JsonObject json = gson.fromJson(responseBody, JsonObject.class);
            String content = json.getAsJsonArray("choices")
                    .get(0).getAsJsonObject()
                    .getAsJsonObject("message")
                    .get("content").getAsString().trim();

            // Add assistant message to history
            JsonObject assistantMsg = new JsonObject();
            assistantMsg.addProperty("role", "assistant");
            assistantMsg.addProperty("content", content);
            history.add(assistantMsg);

            // Keep history manageable (system + last 20 exchanges)
            while (history.size() > 41) {
                history.remove(1);
            }

            log.info("[{}] LLM response: '{}'", callId, content);
            return content;

        } catch (IOException e) {
            log.error("Error calling LLM API", e);
            return null;
        }
    }

    /**
     * Clear conversation history for a call.
     */
    public void clearHistory(String callId) {
        conversationHistory.remove(callId);
    }
}
