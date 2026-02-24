package com.sipai.voiceagent.config;

import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Application configuration loaded from environment variables and .env file.
 */
public class AppConfig {
    private static final Logger log = LoggerFactory.getLogger(AppConfig.class);

    // SIP
    private final String sipHost;
    private final int sipPort;
    private final String sipTransport;

    // RTP
    private final int rtpPortMin;
    private final int rtpPortMax;

    // AI Provider
    private final String aiProvider; // "openai" or "groq"
    private final String openaiApiKey;
    private final String groqApiKey;
    private final String openaiBaseUrl;
    private final String groqBaseUrl;

    // AI Models
    private final String llmModel;
    private final String ttsModel;
    private final String ttsVoice;
    private final String whisperModel;

    // AI Behavior
    private final String systemPrompt;

    // Audio
    private final int silenceThresholdMs;
    private final int maxRecordingMs;

    public AppConfig() {
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

        this.sipHost = get(dotenv, "SIP_HOST", "0.0.0.0");
        this.sipPort = Integer.parseInt(get(dotenv, "SIP_PORT", "5060"));
        this.sipTransport = get(dotenv, "SIP_TRANSPORT", "udp");

        this.rtpPortMin = Integer.parseInt(get(dotenv, "RTP_PORT_MIN", "20000"));
        this.rtpPortMax = Integer.parseInt(get(dotenv, "RTP_PORT_MAX", "20100"));

        this.aiProvider = get(dotenv, "AI_PROVIDER", "openai");
        this.openaiApiKey = get(dotenv, "OPENAI_API_KEY", "");
        this.groqApiKey = get(dotenv, "GROQ_API_KEY", "");
        this.openaiBaseUrl = get(dotenv, "OPENAI_BASE_URL", "https://api.openai.com/v1");
        this.groqBaseUrl = get(dotenv, "GROQ_BASE_URL", "https://api.groq.com/openai/v1");

        this.llmModel = get(dotenv, "LLM_MODEL", aiProvider.equals("groq") ? "llama-3.3-70b-versatile" : "gpt-4o");
        this.ttsModel = get(dotenv, "TTS_MODEL", "tts-1");
        this.ttsVoice = get(dotenv, "TTS_VOICE", "alloy");
        this.whisperModel = get(dotenv, "WHISPER_MODEL", "whisper-1");

        this.systemPrompt = get(dotenv, "SYSTEM_PROMPT",
                "You are a helpful AI voice assistant on a phone call. Keep responses concise and conversational. Limit responses to 2-3 sentences.");

        this.silenceThresholdMs = Integer.parseInt(get(dotenv, "SILENCE_THRESHOLD_MS", "1500"));
        this.maxRecordingMs = Integer.parseInt(get(dotenv, "MAX_RECORDING_MS", "30000"));

        log.info("Configuration loaded: SIP={}:{}/{}, AI={}, LLM={}", sipHost, sipPort, sipTransport, aiProvider, llmModel);
    }

    private String get(Dotenv dotenv, String key, String defaultValue) {
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) return env;
        String dot = dotenv.get(key);
        if (dot != null && !dot.isBlank()) return dot;
        return defaultValue;
    }

    public String getApiKey() {
        return aiProvider.equalsIgnoreCase("groq") ? groqApiKey : openaiApiKey;
    }

    public String getApiBaseUrl() {
        return aiProvider.equalsIgnoreCase("groq") ? groqBaseUrl : openaiBaseUrl;
    }

    // TTS always uses OpenAI
    public String getTtsApiKey() { return openaiApiKey; }
    public String getTtsBaseUrl() { return openaiBaseUrl; }

    // Whisper always uses OpenAI
    public String getWhisperApiKey() { return openaiApiKey; }
    public String getWhisperBaseUrl() { return openaiBaseUrl; }

    public String getSipHost() { return sipHost; }
    public int getSipPort() { return sipPort; }
    public String getSipTransport() { return sipTransport; }
    public int getRtpPortMin() { return rtpPortMin; }
    public int getRtpPortMax() { return rtpPortMax; }
    public String getAiProvider() { return aiProvider; }
    public String getLlmModel() { return llmModel; }
    public String getTtsModel() { return ttsModel; }
    public String getTtsVoice() { return ttsVoice; }
    public String getWhisperModel() { return whisperModel; }
    public String getSystemPrompt() { return systemPrompt; }
    public int getSilenceThresholdMs() { return silenceThresholdMs; }
    public int getMaxRecordingMs() { return maxRecordingMs; }
}
