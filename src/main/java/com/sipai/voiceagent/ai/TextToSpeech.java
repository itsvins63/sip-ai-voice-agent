package com.sipai.voiceagent.ai;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sipai.voiceagent.config.AppConfig;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * OpenAI TTS API integration for text-to-speech.
 * Returns raw PCM audio at 24kHz, 16-bit, mono.
 */
public class TextToSpeech {
    private static final Logger log = LoggerFactory.getLogger(TextToSpeech.class);

    private final OkHttpClient httpClient;
    private final AppConfig config;
    private final Gson gson = new Gson();

    public TextToSpeech(AppConfig config) {
        this.config = config;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    /**
     * Convert text to speech using OpenAI TTS API.
     * Uses response_format=pcm to get raw 24kHz 16-bit mono PCM.
     *
     * @param text Text to synthesize
     * @return Raw PCM audio bytes (24kHz, 16-bit, mono LE), or null on failure
     */
    public byte[] synthesize(String text) {
        String url = config.getTtsBaseUrl() + "/audio/speech";

        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", config.getTtsModel());
        requestBody.addProperty("input", text);
        requestBody.addProperty("voice", config.getTtsVoice());
        requestBody.addProperty("response_format", "pcm"); // Raw PCM: 24kHz, 16-bit, mono, LE

        RequestBody body = RequestBody.create(
                gson.toJson(requestBody), MediaType.parse("application/json"));

        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + config.getTtsApiKey())
                .header("Content-Type", "application/json")
                .post(body)
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "no body";
                log.error("TTS API error: {} - {}", response.code(), errorBody);
                return null;
            }

            byte[] audioData = response.body().bytes();
            log.info("TTS generated {} bytes of PCM audio for text length {}", audioData.length, text.length());
            return audioData;

        } catch (IOException e) {
            log.error("Error calling TTS API", e);
            return null;
        }
    }
}
