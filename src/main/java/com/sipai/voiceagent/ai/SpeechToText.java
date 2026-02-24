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
 * OpenAI Whisper API integration for speech-to-text.
 */
public class SpeechToText {
    private static final Logger log = LoggerFactory.getLogger(SpeechToText.class);

    private final OkHttpClient httpClient;
    private final AppConfig config;
    private final Gson gson = new Gson();

    public SpeechToText(AppConfig config) {
        this.config = config;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    /**
     * Transcribe WAV audio using OpenAI Whisper API.
     *
     * @param wavData WAV file bytes (8kHz, 16-bit, mono)
     * @return Transcribed text, or null on failure
     */
    public String transcribe(byte[] wavData) {
        String url = config.getWhisperBaseUrl() + "/audio/transcriptions";

        RequestBody fileBody = RequestBody.create(wavData, MediaType.parse("audio/wav"));
        MultipartBody body = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", "audio.wav", fileBody)
                .addFormDataPart("model", config.getWhisperModel())
                .addFormDataPart("response_format", "json")
                .addFormDataPart("language", "en")
                .build();

        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + config.getWhisperApiKey())
                .post(body)
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "no body";
                log.error("Whisper API error: {} - {}", response.code(), errorBody);
                return null;
            }

            String responseBody = response.body().string();
            JsonObject json = gson.fromJson(responseBody, JsonObject.class);
            String text = json.get("text").getAsString().trim();

            log.info("STT result: '{}'", text);
            return text;

        } catch (IOException e) {
            log.error("Error calling Whisper API", e);
            return null;
        }
    }
}
